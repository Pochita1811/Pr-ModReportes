package com.finesa.reportes.cu09;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

@Service
@Profile("!cu09-jdbc")
public class InventarioSintetico implements InventarioPagares {
    private final List<Pagare> elegibles;

    public InventarioSintetico(ObjectMapper mapper,
            @Value("classpath:cu09/datos_sinteticos.json") Resource fixture) throws IOException {
        try (InputStream stream = fixture.getInputStream()) {
            JsonNode datos = mapper.readTree(stream);
            Set<String> productosComfandi = new HashSet<>();
            for (JsonNode producto : datos.required("catalogo").required("filas")) {
                if (!producto.required(0).isNull() && "SPEXPFAV3".equals(producto.required(1).asText())
                        && producto.required(2).asInt() == 4) {
                    productosComfandi.add(producto.required(0).asText());
                }
            }

            List<JsonNode> filas = new ArrayList<>();
            for (JsonNode fila : datos.required("filas")) {
                JsonNode grupo = fila.required(8);
                JsonNode saldo = fila.required(9);
                if (grupo.isIntegralNumber() && grupo.intValue() != 3 && saldo.isNumber()
                        && saldo.decimalValue().signum() > 0 && productosComfandi.contains(texto(fila, 2))) {
                    filas.add(fila);
                }
            }
            filas.sort(Comparator.comparingInt((JsonNode fila) -> fila.required(8).intValue())
                    .thenComparing(fila -> new BigInteger(fila.required(0).asText())));
            elegibles = filas.stream().map(InventarioSintetico::pagare).toList();
        }
    }

    @Override
    public List<Pagare> consultar(FiltrosPagares filtros) {
        filtros.validar();
        return elegibles.stream().filter(filtros::coincide).toList();
    }

    private static Pagare pagare(JsonNode fila) {
        String fecha = texto(fila, 5);
        return new Pagare(texto(fila, 0), texto(fila, 1), texto(fila, 2), texto(fila, 3), texto(fila, 4),
                fecha == null ? null : LocalDate.parse(fecha), texto(fila, 6), texto(fila, 7));
    }

    private static String texto(JsonNode fila, int indice) {
        return fila.required(indice).isNull() ? null : fila.required(indice).asText();
    }
}
