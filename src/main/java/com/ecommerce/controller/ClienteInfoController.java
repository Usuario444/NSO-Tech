package com.ecommerce.controller;

import com.ecommerce.model.dto.ClienteInfoDTO;
import com.ecommerce.model.dto.PaginaDTO;
import com.ecommerce.model.document.Comentario;
import com.ecommerce.service.ClienteInfoService;
import com.ecommerce.model.document.Preferencias;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequestMapping("/api/clientes-info/{idCliente}")
public class ClienteInfoController {
    private final ClienteInfoService perfiles;

    public ClienteInfoController(ClienteInfoService perfiles) {
        this.perfiles = perfiles;
    }

    @GetMapping
    public ClienteInfoDTO consultar(@PathVariable Integer idCliente) {
        return perfiles.obtener(idCliente);
    }

    @PostMapping("/comentarios")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registrarComentario(@PathVariable Integer idCliente, @Valid @RequestBody ComentarioSolicitud solicitud) {
        perfiles.registrarComentario(idCliente, solicitud.texto());
    }

    @GetMapping("/resumen")
    public ClienteInfoDTO resumen(@PathVariable Integer idCliente) {
        return perfiles.resumen(idCliente);
    }

    @GetMapping("/comentarios")
    public PaginaDTO<Comentario> comentarios(
            @PathVariable Integer idCliente,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limite) {
        return perfiles.comentarios(idCliente, pagina, limite);
    }

    @PutMapping("/preferencias")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void guardarPreferencias(@PathVariable Integer idCliente, @Valid @RequestBody PreferenciasSolicitud solicitud) {
        perfiles.guardarPreferencias(idCliente, new Preferencias(solicitud.idioma().strip(),
                solicitud.metodoPago().strip(), solicitud.notificaciones()));
    }

    public record ComentarioSolicitud(@NotBlank @Size(max = 1000) String texto) {}

    public record PreferenciasSolicitud(@NotBlank @Size(max = 20) String idioma,
                                        @NotBlank @Size(max = 40) String metodoPago,
                                        @NotNull Boolean notificaciones) {}
}
