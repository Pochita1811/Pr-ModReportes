package com.finesa.reportes.cu09;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnNotWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Component
@Profile("cu09-jdbc")
@ConditionalOnNotWebApplication
@ConditionalOnProperty(name = "cu09.jdbc.validar-inventario", havingValue = "true")
class Cu09JdbcValidacion implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(Cu09JdbcValidacion.class);
    private final InventarioController controlador;

    Cu09JdbcValidacion(InventarioController controlador) {
        this.controlador = controlador;
    }

    @Override
    public void run(ApplicationArguments argumentos) throws IOException {
        FiltrosPagares sinFiltros = new FiltrosPagares(null, null, null, null);
        Pagare muestra = listar(sinFiltros, 0, 50).filas().stream()
                .filter(fila -> fila.credito() != null && fila.producto() != null && fila.fechaDesembolso() != null)
                .findFirst().orElseThrow(() -> new IllegalStateException("Falta una muestra con crédito, producto y fecha."));

        String credito = muestra.credito();
        String producto = muestra.producto();
        LocalDate dia = muestra.fechaDesembolso();
        FiltrosPagares porCredito = new FiltrosPagares(credito, null, null, null);
        List<Pagare> esperadas = leerPaginas(porCredito);
        Assert.state(!esperadas.isEmpty() && esperadas.stream().allMatch(fila -> credito.equals(fila.credito())),
                "El listado no respeta el filtro de crédito.");

        verificar(porCredito, esperadas);
        verificar(new FiltrosPagares(credito, producto, null, null), esperadas);
        verificar(new FiltrosPagares(credito, producto, dia, dia), esperadas);
        verificar(new FiltrosPagares(credito, null, dia, null), esperadas);
        verificar(new FiltrosPagares(credito, null, null, dia), esperadas);
        verificar(new FiltrosPagares(credito, producto + "-CU09-VERIFICACION", dia, dia), esperadas);
        LOG.info("CU09_JDBC_VALIDACION_OK");
    }

    private void verificar(FiltrosPagares filtros, List<Pagare> porCredito) throws IOException {
        List<Pagare> esperadas = porCredito.stream().filter(filtros::coincide).toList();
        Assert.state(leerPaginas(filtros).equals(esperadas), "El listado no coincide con los filtros esperados.");
        byte[] archivo = controlador.descargar(filtros).getBody();
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(Objects.requireNonNull(archivo)))) {
            Sheet hoja = libro.getSheet("Datos");
            Assert.state(hoja != null && hoja.getLastRowNum() == esperadas.size(),
                    "El Excel no coincide con el tamaño del listado filtrado.");
            for (int indice = 0; indice < esperadas.size(); indice++) {
                Assert.state(coincide(hoja.getRow(indice + 1), esperadas.get(indice)),
                        "El Excel no coincide con los valores del listado filtrado.");
            }
        }
    }

    private List<Pagare> leerPaginas(FiltrosPagares filtros) {
        int limite = 5;
        InventarioPagares.Pagina primera = listar(filtros, 0, limite);
        Assert.state(primera.total() <= 100, "La muestra de verificación supera el límite de 100 filas por crédito.");
        List<Pagare> resultado = new ArrayList<>(primera.filas());
        for (int pagina = 1; (long) pagina * limite < primera.total(); pagina++) {
            resultado.addAll(listar(filtros, pagina, limite).filas());
        }
        Assert.state(resultado.size() == primera.total(), "El total del listado cambió al recorrer las páginas.");
        return resultado;
    }

    private InventarioPagares.Pagina listar(FiltrosPagares filtros, int pagina, int limite) {
        return Objects.requireNonNull(controlador.listar(filtros, pagina, limite).getBody());
    }

    private static boolean coincide(Row fila, Pagare pagare) {
        Cell celda = fila.getCell(5, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        LocalDate fecha = celda == null ? null : celda.getLocalDateTimeCellValue().toLocalDate();
        return new Pagare(texto(fila, 0), texto(fila, 1),
                texto(fila, 2), texto(fila, 3), texto(fila, 4), fecha, texto(fila, 6), texto(fila, 7)).equals(pagare);
    }

    private static String texto(Row fila, int indice) {
        Cell celda = fila.getCell(indice, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        return celda == null ? null : celda.getStringCellValue();
    }
}
