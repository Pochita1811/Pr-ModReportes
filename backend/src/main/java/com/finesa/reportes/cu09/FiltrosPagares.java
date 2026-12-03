package com.finesa.reportes.cu09;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.BindParam;
import org.springframework.web.server.ResponseStatusException;

public record FiltrosPagares(
        String credito,
        String producto,
        @BindParam("fecha_desde") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
        @BindParam("fecha_hasta") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta) {

    void validar() {
        if (fechaDesde != null && fechaHasta != null && fechaDesde.isAfter(fechaHasta)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La fecha inicial debe ser anterior o igual a la fecha final.");
        }
    }

    boolean coincide(Pagare pagare) {
        return (credito == null || credito.isBlank() || credito.strip().equals(pagare.credito()))
                && (producto == null || producto.isBlank() || producto.strip().equals(pagare.producto()))
                && (fechaDesde == null || pagare.fechaDesembolso() != null
                    && !pagare.fechaDesembolso().isBefore(fechaDesde))
                && (fechaHasta == null || pagare.fechaDesembolso() != null
                    && !pagare.fechaDesembolso().isAfter(fechaHasta));
    }
}
