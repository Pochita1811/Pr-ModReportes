package com.finesa.reportes.cu09;

import java.io.IOException;
import com.finesa.reportes.cu09.InventarioPagares.Pagina;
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
    private final InventarioPagares inventario;

    InventarioController(InventarioPagares inventario) {
        this.inventario = inventario;
    }

    @GetMapping
    ResponseEntity<Pagina> listar(@ModelAttribute FiltrosPagares filtros,
                  @RequestParam(defaultValue = "0") int pagina,
                  @RequestParam(defaultValue = "5") int limite) {
        if (pagina < 0 || limite < 1 || limite > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginación no válida.");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(inventario.listar(filtros, pagina, limite));
    }

    @GetMapping("/excel")
    ResponseEntity<byte[]> descargar(@ModelAttribute FiltrosPagares filtros) throws IOException {
        byte[] archivo = ExcelPagares.generar(inventario.consultar(filtros));
        return ResponseEntity.ok().contentType(XLSX).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("Inventario_Pagares_COMFANDI.xlsx").build().toString())
                .body(archivo);
    }

}
