package com.finesa.reportes.cu09;

import com.ibm.as400.access.AS400JDBCDataSource;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("cu09-jdbc")
class InventarioJdbc implements InventarioPagares {
    private static final Logger LOG = LoggerFactory.getLogger(InventarioJdbc.class);
    private static final String BASE = """
            WITH origen AS (
                SELECT BIGINT(L.L01NPR) AS CREDITO, S.S23DGR AS GRUPO,
                       TRIM(CAST(L.L01NPO AS VARCHAR(64))) AS PRODUCTO,
                       L.L01NID AS NIT, C.C40NOM AS NOMBRE,
                       TRIM(CAST(L.L01FDE AS VARCHAR(32))) AS FECHA_ORIGEN,
                       BIGINT(G.S92NRG) AS GARANTIA, G.S92NPL AS PLACA, P.S08GRU AS CODIGO_GRUPO
                FROM %1$s.SIIL01 L
                LEFT JOIN (
                    SELECT D.L18NPR, A.S92NRG, A.S92NPL FROM %1$s.SIIL18 D
                    INNER JOIN %1$s.SIIF92 A ON D.L18NRG = A.S92NRG
                ) G ON L.L01NPR = G.L18NPR
                LEFT JOIN %1$s.SIIC40 C ON L.L01NID = C.C40NID
                LEFT JOIN %1$s.SIIC41 F ON C.C40NID = F.C41NID
                INNER JOIN %1$s.SIIF08 P ON L.L01NPO = P.S08NTR
                LEFT JOIN %1$s.SIIF23 S ON P.S08GRU = S.S23NGR
                WHERE L.L01VSA > 0 AND P.S08GRU <> 3 AND L.L01NPO IN (
                    SELECT S27CPA FROM %1$s.SIIS27 WHERE S27NPR = 'SPEXPFAV3' AND S27NAR = 4
                )
            ), inventario AS (
                SELECT origen.*,
                       TRY_CAST(CASE WHEN LENGTH(FECHA_ORIGEN) = 8 THEN
                           SUBSTR(FECHA_ORIGEN, 1, 4) || '-' || SUBSTR(FECHA_ORIGEN, 5, 2)
                           || '-' || SUBSTR(FECHA_ORIGEN, 7, 2)
                           ELSE LEFT(FECHA_ORIGEN, 10) END AS DATE) AS FECHA_DESEMBOLSO
                FROM origen
            )
            """;
    private static final String COLUMNAS = "SELECT CREDITO, GRUPO, PRODUCTO, NIT, NOMBRE, FECHA_DESEMBOLSO, GARANTIA, PLACA";
    private static final String ORDEN = " ORDER BY CODIGO_GRUPO, CREDITO, GARANTIA, PRODUCTO, NIT, "
            + "FECHA_DESEMBOLSO, PLACA, GRUPO, NOMBRE";

    private final AS400JDBCDataSource origen;
    private final String base;

    InventarioJdbc(AS400JDBCDataSource origen) {
        this.origen = origen;
        this.base = BASE.formatted("\"" + origen.getLibraries() + "\"");
    }

    @Override
    public List<Pagare> consultar(FiltrosPagares filtros) {
        Seleccion seleccion = Seleccion.con(filtros);
        try (Connection conexion = abrirLectura()) {
            return leer(conexion, base + COLUMNAS + seleccion.where() + ORDEN, seleccion.valores());
        } catch (SQLException error) {
            throw indisponible(error);
        }
    }

    @Override
    public Pagina listar(FiltrosPagares filtros, int pagina, int limite) {
        Seleccion seleccion = Seleccion.con(filtros);
        try (Connection conexion = abrirLectura()) {
            long total;
            try (PreparedStatement consulta = preparar(conexion, base + "SELECT COUNT(*)" + seleccion.where(),
                    seleccion.valores()); ResultSet filas = consulta.executeQuery()) {
                filas.next();
                total = filas.getLong(1);
            }
            long inicio = (long) pagina * limite;
            if (inicio >= total) {
                return new Pagina(List.of(), total, pagina, limite);
            }
            String rango = " OFFSET " + inicio + " ROWS FETCH NEXT " + limite + " ROWS ONLY";
            List<Pagare> filas = leer(conexion, base + COLUMNAS + seleccion.where() + ORDEN + rango, seleccion.valores());
            return new Pagina(filas, total, pagina, limite);
        } catch (SQLException error) {
            throw indisponible(error);
        }
    }

    private Connection abrirLectura() throws SQLException {
        Connection conexion = origen.getConnection();
        try {
            if (conexion.isReadOnly()) {
                return conexion;
            }
            throw new SQLException("El controlador no confirmó el modo de solo lectura.");
        } catch (SQLException error) {
            try {
                conexion.close();
            } catch (SQLException cierre) {
                error.addSuppressed(cierre);
            }
            throw error;
        }
    }

    private static List<Pagare> leer(Connection conexion, String sql, List<Object> valores) throws SQLException {
        try (PreparedStatement consulta = preparar(conexion, sql, valores); ResultSet filas = consulta.executeQuery()) {
            List<Pagare> resultado = new ArrayList<>();
            while (filas.next()) {
                Date fecha = filas.getDate("FECHA_DESEMBOLSO");
                resultado.add(new Pagare(filas.getString("CREDITO"), filas.getString("GRUPO"),
                        filas.getString("PRODUCTO"), filas.getString("NIT"), filas.getString("NOMBRE"),
                        fecha == null ? null : fecha.toLocalDate(), filas.getString("GARANTIA"), filas.getString("PLACA")));
            }
            return resultado;
        }
    }

    private static PreparedStatement preparar(Connection conexion, String sql, List<Object> valores) throws SQLException {
        PreparedStatement consulta = conexion.prepareStatement(sql);
        try {
            consulta.setQueryTimeout(20);
            for (int posicion = 0; posicion < valores.size(); posicion++) {
                consulta.setObject(posicion + 1, valores.get(posicion));
            }
            return consulta;
        } catch (SQLException error) {
            try {
                consulta.close();
            } catch (SQLException cierre) {
                error.addSuppressed(cierre);
            }
            throw error;
        }
    }

    private static ResponseStatusException indisponible(SQLException error) {
        String estado = error.getSQLState();
        LOG.warn("No se pudo consultar CU-09 (SQLState {}).",
                estado != null && estado.matches("[A-Z0-9]{5}") ? estado : "desconocido");
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No se pudo consultar el inventario.");
    }

    private record Seleccion(String where, List<Object> valores) {
        static Seleccion con(FiltrosPagares filtros) {
            filtros.validar();
            StringBuilder sentencias = new StringBuilder(" FROM inventario WHERE 1 = 1");
            List<Object> valores = new ArrayList<>();
            if (filtros.credito() != null && !filtros.credito().isBlank()) {
                String credito = filtros.credito().strip();
                try {
                    if (!credito.matches("[0-9]+")) {
                        throw new NumberFormatException();
                    }
                    valores.add(Long.parseLong(credito));
                    sentencias.append(" AND CREDITO = ?");
                } catch (NumberFormatException error) {
                    sentencias.append(" AND 1 = 0");
                }
            }
            if (filtros.producto() != null && !filtros.producto().isBlank()) {
                sentencias.append(" AND PRODUCTO = ?");
                valores.add(filtros.producto().strip());
            }
            agregarFecha(sentencias, valores, " AND FECHA_DESEMBOLSO >= ?", filtros.fechaDesde());
            agregarFecha(sentencias, valores, " AND FECHA_DESEMBOLSO <= ?", filtros.fechaHasta());
            return new Seleccion(sentencias.toString(), valores);
        }

        private static void agregarFecha(StringBuilder sql, List<Object> valores, String operador, LocalDate fecha) {
            if (fecha != null) {
                sql.append(operador);
                valores.add(Date.valueOf(fecha));
            }
        }
    }
}
