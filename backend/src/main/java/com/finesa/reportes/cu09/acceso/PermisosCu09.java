package com.finesa.reportes.cu09.acceso;

import com.ibm.as400.access.AS400JDBCDataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
@Profile("cu09-microad")
class PermisosCu09 {
    private static final Logger LOG = LoggerFactory.getLogger(PermisosCu09.class);
    private static final Derechos SIN_DERECHOS = new Derechos(false, false);
    private static final String REPORTE = "FINESAAS.SIILFVRECF";
    private final ObjectProvider<AS400JDBCDataSource> origen;
    private final String dominioAd;

    PermisosCu09(ObjectProvider<AS400JDBCDataSource> origen,
                 @Value("${cu09.microad.dominio-ad}") String dominioAd) {
        this.origen = origen;
        this.dominioAd = dominioAd.strip();
    }

    Derechos obtener(Authentication autenticacion) {
        if (autenticacion == null || !(autenticacion.getPrincipal() instanceof ClienteMicroAd.Identidad identidad)) {
            return SIN_DERECHOS;
        }
        AS400JDBCDataSource datos = origen.getIfAvailable();
        if (datos == null) {
            return SIN_DERECHOS;
        }

        Set<String> etiquetas = etiquetas(identidad);
        String biblioteca = "\"" + datos.getLibraries() + "\"";
        String marcadores = String.join(", ", Collections.nCopies(etiquetas.size(), "?"));
        String sql = "WITH GRUPOS AS (SELECT GROUPID FROM " + biblioteca + ".\"REP_uggroups\""
                + " WHERE TRIM(UPPER(LABEL)) IN (" + marcadores + "))"
                + " SELECT ACCESSMASK FROM " + biblioteca + ".\"REP_ugrights\" WHERE TABLENAME = ?"
                + " AND (GROUPID IN (SELECT GROUPID FROM GRUPOS)"
                + (identidad.gruposAd() == null ? "" : " OR (GROUPID = -2 AND NOT EXISTS (SELECT 1 FROM GRUPOS))")
                + ")";
        try (Connection conexion = datos.getConnection()) {
            if (!conexion.isReadOnly()) {
                LOG.warn("CU-09: la conexión de permisos no confirmó el modo de solo lectura.");
                return SIN_DERECHOS;
            }
            try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
                consulta.setQueryTimeout(10);
                int indice = 1;
                for (String etiqueta : etiquetas) {
                    consulta.setString(indice++, etiqueta);
                }
                consulta.setString(indice, REPORTE);
                try (ResultSet resultados = consulta.executeQuery()) {
                    boolean consultar = false;
                    boolean exportar = false;
                    while (resultados.next()) {
                        String mascara = Objects.toString(resultados.getString(1), "");
                        consultar |= mascara.contains("S");
                        exportar |= mascara.contains("P");
                    }
                    return new Derechos(consultar, exportar);
                }
            }
        } catch (SQLException error) {
            String estado = error.getSQLState();
            LOG.warn("CU-09: no se pudo leer la autorización (SQLState {}).",
                    estado != null && estado.matches("[A-Z0-9]{5}") ? estado : "desconocido");
            return SIN_DERECHOS;
        }
    }

    private Set<String> etiquetas(ClienteMicroAd.Identidad identidad) {
        Set<String> etiquetas = new LinkedHashSet<>();
        String usuario = identidad.usuario().strip();
        etiquetas.add(usuario.toUpperCase(Locale.ROOT));
        int arroba = usuario.indexOf('@');
        if (arroba > 0 && !dominioAd.isEmpty() && dominioAd.equalsIgnoreCase(usuario.substring(arroba + 1))) {
            etiquetas.add(usuario.substring(0, arroba).toUpperCase(Locale.ROOT));
        }
        if (identidad.gruposAd() != null) {
            identidad.gruposAd().stream().filter(Objects::nonNull).map(String::strip).filter(grupo -> !grupo.isEmpty())
                    .map(grupo -> grupo.toUpperCase(Locale.ROOT)).forEach(etiquetas::add);
        }
        return etiquetas;
    }

    record Derechos(boolean consultar, boolean exportar) {
    }
}
