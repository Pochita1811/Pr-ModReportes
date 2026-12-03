package com.finesa.reportes.cu09;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

final class ExcelPagares {
    private static final List<String> COLUMNAS = List.of("CREDITO", "GRUPO", "PRODUCTO", "NIT", "NOMBRE",
            "FECHA_DESEMBOLSO", "GARANTIA", "PLACA");

    private ExcelPagares() {
    }

    static byte[] generar(List<Pagare> pagares) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Datos");
            Font negrita = workbook.createFont();
            negrita.setBold(true);
            CellStyle encabezado = workbook.createCellStyle();
            encabezado.setFont(negrita);
            CellStyle fecha = workbook.createCellStyle();
            fecha.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));

            Row titulos = sheet.createRow(0);
            int[] anchos = {16, 24, 13, 16, 30, 24, 16, 12};
            for (int columna = 0; columna < COLUMNAS.size(); columna++) {
                titulos.createCell(columna).setCellValue(COLUMNAS.get(columna));
                titulos.getCell(columna).setCellStyle(encabezado);
                sheet.setColumnWidth(columna, anchos[columna] * 256);
            }
            sheet.createFreezePane(0, 1);

            int indice = 1;
            for (Pagare pagare : pagares) {
                Row fila = sheet.createRow(indice++);
                escribirTexto(fila, 0, pagare.credito());
                escribirTexto(fila, 1, pagare.grupo());
                escribirTexto(fila, 2, pagare.producto());
                escribirTexto(fila, 3, pagare.nit());
                escribirTexto(fila, 4, pagare.nombre());
                if (pagare.fechaDesembolso() != null) {
                    fila.createCell(5).setCellValue(pagare.fechaDesembolso());
                    fila.getCell(5).setCellStyle(fecha);
                }
                escribirTexto(fila, 6, pagare.garantia());
                escribirTexto(fila, 7, pagare.placa());
            }
            workbook.write(bytes);
            return bytes.toByteArray();
        }
    }

    private static void escribirTexto(Row fila, int columna, String valor) {
        if (valor != null) {
            fila.createCell(columna).setCellValue(valor);
        }
    }
}
