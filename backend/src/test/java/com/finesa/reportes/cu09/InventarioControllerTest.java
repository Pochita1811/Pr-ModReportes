package com.finesa.reportes.cu09;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class InventarioControllerTest {
    private static final String LISTADO = "/api/cu-09";
    private static final String EXCEL = LISTADO + "/excel";
    private static final List<String> CAMPOS = List.of("credito", "grupo", "producto", "nit", "nombre",
            "fechaDesembolso", "garantia", "placa");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    static Stream<Arguments> escenarios() {
        return Stream.of(
                Arguments.of("S0", Map.of(), "Datos", 6),
                Arguments.of("S1", Map.of("credito", "0000000101"), "Crédito", 2),
                Arguments.of("S2", Map.of("producto", "702", "fecha_desde", "2026-06-01",
                        "fecha_hasta", "2026-06-30"), "Producto y fechas", 2),
                Arguments.of("S3", Map.of("credito", "0000000999"), "Sin resultados", 0),
                Arguments.of("S4", Map.of(), "Datos", 6));
    }

    @ParameterizedTest(name = "{0} · listado y Excel coinciden con {2}")
    @MethodSource("escenarios")
    void listadoYExcelCoincidenConElOraculo(String escenario, Map<String, String> filtros, String hoja, int total)
            throws Exception {
        if (escenario.equals("S4")) {
            mvc.perform(get(LISTADO).param("producto", "702").param("fecha_desde", "2026-06-01")
                    .param("fecha_hasta", "2026-06-30")).andExpect(jsonPath("$.total").value(2));
        }

        byte[] xlsx = mvc.perform(solicitud(EXCEL, filtros).param("pagina", "1").param("limite", "2"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"Inventario_Pagares_COMFANDI.xlsx\""))
                .andReturn().getResponse().getContentAsByteArray();

        String respuesta = mvc.perform(solicitud(LISTADO, filtros).param("limite", "100"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(total))
                .andExpect(header().doesNotExist("Content-Disposition"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        List<List<String>> listado = new ArrayList<>();
        for (JsonNode fila : mapper.readTree(respuesta).required("filas")) {
            listado.add(CAMPOS.stream().map(campo -> fila.required(campo).asText(null)).toList());
        }

        try (InputStream referencia = new ClassPathResource("cu09/CU-09_Excel_esperado.xlsx").getInputStream();
             XSSFWorkbook esperado = new XSSFWorkbook(referencia);
             XSSFWorkbook generado = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet origen = esperado.getSheet(hoja);
            Sheet exportado = generado.getSheet("Datos");
            assertThat(generado.getNumberOfSheets()).isEqualTo(1);
            assertThat(exportado.getLastRowNum()).isEqualTo(total);
            assertThat(exportado.getRow(0).getLastCellNum()).isEqualTo(origen.getRow(0).getLastCellNum());
            assertThat(valores(exportado.getRow(0))).isEqualTo(valores(origen.getRow(0)));

            List<List<String>> obtenidas = new ArrayList<>();
            List<List<String>> esperadas = new ArrayList<>();
            for (int i = 1; i <= total; i++) {
                obtenidas.add(valores(exportado.getRow(i)));
                esperadas.add(valores(origen.getRow(i)));
            }
            assertThat(obtenidas).containsExactlyInAnyOrderElementsOf(esperadas);
            assertThat(listado).containsExactlyElementsOf(obtenidas);
        }
    }

    @Test
    void paginaElListadoSinCambiarElTotal() throws Exception {
        mvc.perform(get(LISTADO).param("pagina", "1").param("limite", "5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(6))
                .andExpect(jsonPath("$.filas.length()").value(1))
                .andExpect(jsonPath("$.filas[0].credito").value("0000000104"));
    }

    @Test
    void rechazaFechasInvalidasYSolicitudesDePaginacionFueraDeRango() throws Exception {
        mvc.perform(get(EXCEL).param("fecha_desde", "2026-06-30").param("fecha_hasta", "2026-06-01"))
                .andExpect(status().isBadRequest()).andExpect(header().doesNotExist("Content-Disposition"));
        mvc.perform(get(LISTADO).param("fecha_desde", "2026-02-30")).andExpect(status().isBadRequest());
        mvc.perform(get(LISTADO).param("limite", "101")).andExpect(status().isBadRequest());
    }

    private static MockHttpServletRequestBuilder solicitud(String endpoint, Map<String, String> filtros) {
        MockHttpServletRequestBuilder peticion = get(endpoint);
        filtros.forEach(peticion::param);
        return peticion;
    }

    private static List<String> valores(Row fila) {
        List<String> celdas = new ArrayList<>();
        for (int i = 0; i < CAMPOS.size(); i++) {
            Cell celda = fila.getCell(i, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            if (celda == null) {
                celdas.add(null);
            } else if (i == 5 && fila.getRowNum() > 0) {
                assertThat(celda.getCellType()).isEqualTo(CellType.NUMERIC);
                assertThat(DateUtil.isCellDateFormatted(celda)).isTrue();
                celdas.add(celda.getLocalDateTimeCellValue().toLocalDate().toString());
            } else {
                assertThat(celda.getCellType()).isEqualTo(CellType.STRING);
                celdas.add(celda.getStringCellValue());
            }
        }
        return celdas;
    }
}
