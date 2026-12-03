package com.finesa.reportes.cu09;

import com.ibm.as400.access.AS400JDBCDataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("cu09-jdbc")
@ConditionalOnProperty(name = "cu09.jdbc.probe", havingValue = "true")
class Cu09JdbcProbe implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(Cu09JdbcProbe.class);
    private final AS400JDBCDataSource origen;

    Cu09JdbcProbe(AS400JDBCDataSource origen) {
        this.origen = origen;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        String biblioteca = origen.getLibraries();
        try (Connection conexion = origen.getConnection()) {
            if (!conexion.isReadOnly()) {
                throw new IllegalStateException("El controlador JDBC no confirmó el modo de solo lectura.");
            }
            inspeccionar(conexion, "SELECT L01NPR, L01NPO, L01FDE FROM \"%s\".SIIL01 WHERE 1 = 0".formatted(biblioteca));
            inspeccionar(conexion, "SELECT S27CPA FROM \"%s\".SIIS27 WHERE 1 = 0".formatted(biblioteca));
            LOG.info("CU-09: acceso JDBC de lectura y metadatos comprobados.");
        } catch (SQLException error) {
            String estado = error.getSQLState();
            String codigo = estado != null && estado.matches("[A-Z0-9]{5}") ? estado : "desconocido";
            throw new IllegalStateException("Falló la verificación JDBC de CU-09 (SQLState " + codigo + ").");
        }
    }

    private static void inspeccionar(Connection conexion, String consulta) throws SQLException {
        try (PreparedStatement lectura = conexion.prepareStatement(consulta)) {
            lectura.setQueryTimeout(10);
            try (ResultSet filas = lectura.executeQuery()) {
                ResultSetMetaData columnas = filas.getMetaData();
                for (int posicion = 1; posicion <= columnas.getColumnCount(); posicion++) {
                    LOG.info("CU-09: columna {}, tipo {}, precisión {}, escala {}", columnas.getColumnLabel(posicion),
                            columnas.getColumnTypeName(posicion), columnas.getPrecision(posicion), columnas.getScale(posicion));
                }
            }
        }
    }
}
