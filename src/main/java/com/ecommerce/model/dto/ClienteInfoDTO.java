package com.ecommerce.model.dto;

import com.ecommerce.model.document.ClienteInfo;
import com.ecommerce.model.document.Comentario;
import com.ecommerce.model.document.Preferencias;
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

}
