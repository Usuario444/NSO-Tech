package com.ecommerce.model.dto;

import com.ecommerce.model.document.Comentario;
import com.ecommerce.model.document.Preferencias;
import java.math.BigDecimal;
import java.util.List;

public record ClienteIntegradoDTO(ClienteDTO cliente, PaginaDTO<PedidoConDetalleDTO> pedidos,
                                  BigDecimal totalHistoricoComprado, boolean perfilMongoDisponible,
                                  List<Comentario> comentarios, Preferencias preferencias) {
}
