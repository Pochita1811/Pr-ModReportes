package com.finesa.reportes.cu09;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class FiltrosPagaresTest {
    private final LocalDate fecha = LocalDate.of(2026, 6, 15);
    private final Pagare pagare = new Pagare("0000000101", "Grupo", "702", "0001", "Cliente de prueba",
            fecha, null, null);

    @Test
    void comparaIdentificadoresComoTextoYAplicaAmbosExtremosInclusivos() {
        assertThat(new FiltrosPagares("0000000101", "702", fecha, fecha).coincide(pagare)).isTrue();
        assertThat(new FiltrosPagares("101", null, null, null).coincide(pagare)).isFalse();
        assertThat(new FiltrosPagares(null, "701", fecha, fecha).coincide(pagare)).isFalse();
        assertThat(new FiltrosPagares(null, null, fecha.plusDays(1), null).coincide(pagare)).isFalse();
        assertThat(new FiltrosPagares(null, null, null, fecha.minusDays(1)).coincide(pagare)).isFalse();
    }

    @Test
    void rechazaUnRangoInvertido() {
        assertThatThrownBy(() -> new FiltrosPagares(null, null, fecha, fecha.minusDays(1)).validar())
                .isInstanceOf(ResponseStatusException.class);
    }
}
