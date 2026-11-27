package com.ecommerce.model.document;

import java.time.Instant;
import org.springframework.data.mongodb.core.mapping.Field;

public record Comentario(String texto, Instant fecha, @Field("id_pedido") Integer idPedido) {
}
