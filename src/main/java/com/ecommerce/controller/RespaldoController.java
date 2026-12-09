package com.ecommerce.controller;

import com.ecommerce.service.respaldo.RespaldoService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/respaldos")
public class RespaldoController {
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss")
            .withZone(ZoneOffset.UTC);
    private final RespaldoService respaldos;

    public RespaldoController(RespaldoService respaldos) {
        this.respaldos = respaldos;
    }

    @GetMapping
    public RespaldoService.Disponibilidad disponibilidad() {
        return respaldos.disponibilidad();
    }

    @PostMapping("/exportar")
    public void exportar(HttpServletResponse respuesta) throws IOException {
        respaldos.exportar(bytes -> {
            respuesta.setContentType("application/zip");
            respuesta.setContentLengthLong(bytes);
            respuesta.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                    "attachment; filename=nso-tech-" + FECHA.format(Instant.now()) + "Z.zip");
            return respuesta.getOutputStream();
        });
    }

    @PostMapping(path = "/restaurar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RespaldoService.Resultado restaurar(@RequestParam MultipartFile archivo) throws IOException {
        try (var entrada = archivo.getInputStream()) {
            return respaldos.restaurar(entrada);
        }
    }
}
