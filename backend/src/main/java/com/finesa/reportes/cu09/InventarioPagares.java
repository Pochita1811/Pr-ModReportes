package com.finesa.reportes.cu09;

import java.util.List;

interface InventarioPagares {
    List<Pagare> consultar(FiltrosPagares filtros);

    default Pagina listar(FiltrosPagares filtros, int pagina, int limite) {
        List<Pagare> filas = consultar(filtros);
        int desde = (int) Math.min((long) pagina * limite, filas.size());
        int hasta = desde + Math.min(limite, filas.size() - desde);
        return new Pagina(filas.subList(desde, hasta), filas.size(), pagina, limite);
    }

    record Pagina(List<Pagare> filas, long total, int pagina, int limite) {
    }
}
