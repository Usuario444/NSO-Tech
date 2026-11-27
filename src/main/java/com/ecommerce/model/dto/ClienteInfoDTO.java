package com.ecommerce.model.dto;

import com.ecommerce.model.document.ClienteInfo;
import com.ecommerce.model.document.Comentario;
import com.ecommerce.model.document.Preferencias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ClienteInfoDTO(Integer idCliente, boolean perfilRegistrado,
                            List<Comentario> comentarios, Preferencias preferencias) {
    public static ClienteInfoDTO desde(ClienteInfo perfil) {
        List<Comentario> comentarios = perfil.comentarios() == null ? List.of() : perfil.comentarios();
        return new ClienteInfoDTO(perfil.idCliente(), true, comentarios, perfil.preferencias());
    }

    public static ClienteInfoDTO sinPerfil(Integer idCliente) {
        return new ClienteInfoDTO(idCliente, false, List.of(), null);
    }

    public record ComentarioSolicitud(
            @NotBlank(message = "Escribe un comentario.")
            @Size(max = 1000, message = "El comentario puede tener hasta 1000 caracteres.") String texto,
            @Positive(message = "Elige un pedido válido.") Integer idPedido) {
    }

    public record PreferenciasSolicitud(
            @NotBlank(message = "Indica el idioma.")
            @Size(max = 10, message = "El código de idioma puede tener hasta 10 caracteres.")
            @Pattern(regexp = "[A-Za-z]{2,3}(?:-[A-Za-z]{4})?(?:-(?:[A-Za-z]{2}|[0-9]{3}))?",
                    message = "Usa un código de idioma como ES o ES-PE.") String idioma,
            @NotBlank(message = "Indica el método de pago.")
            @Size(max = 80, message = "El método de pago puede tener hasta 80 caracteres.")
            @Pattern(regexp = "[^\\p{Cc}]*\\p{L}[^\\p{Cc}]*",
                    message = "El método de pago debe incluir al menos una letra.") String metodoPago,
            @NotNull(message = "Indica si el cliente recibe notificaciones.") Boolean notificaciones) {
    }
}
