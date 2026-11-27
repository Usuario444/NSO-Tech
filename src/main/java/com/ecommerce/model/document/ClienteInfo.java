package com.ecommerce.model.document;

import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "clientes_info")
public record ClienteInfo(
        @Id String id,
        @Field("id_cliente") Integer idCliente,
        List<Comentario> comentarios,
        Preferencias preferencias) {
}
