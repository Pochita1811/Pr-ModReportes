package com.finesa.reportes.cu09;

import java.time.LocalDate;

public record Pagare(String credito, String grupo, String producto, String nit, String nombre,
                     LocalDate fechaDesembolso, String garantia, String placa) {
}
