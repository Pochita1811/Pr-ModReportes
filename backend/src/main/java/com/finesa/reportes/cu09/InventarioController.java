package com.finesa.reportes.cu09;

import java.io.IOException;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/cu-09")
public class InventarioController {
    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private final InventarioSintetico inventario;

    public InventarioController(InventarioSintetico inventario) {
        this.inventario = inventario;
    }

    @GetMapping
    Pagina listar(@ModelAttribute FiltrosPagares filtros,
                  @RequestParam(defaultValue = "0") int pagina,
                  @RequestParam(defaultValue = "5") int limite) {
        if (pagina < 0 || limite < 1 || limite > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginación no válida.");
        }
        List<Pagare> filas = inventario.consultar(filtros);
        int desde = (int) Math.min((long) pagina * limite, filas.size());
        int hasta = Math.min(desde + limite, filas.size());
        return new Pagina(filas.subList(desde, hasta), filas.size(), pagina, limite);
    }

    @GetMapping("/excel")
    ResponseEntity<byte[]> descargar(@ModelAttribute FiltrosPagares filtros) throws IOException {
        byte[] archivo = ExcelPagares.generar(inventario.consultar(filtros));
        return ResponseEntity.ok().contentType(XLSX).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("Inventario_Pagares_COMFANDI.xlsx").build().toString())
                .body(archivo);
    }

    record Pagina(List<Pagare> filas, int total, int pagina, int limite) {
    }
}
