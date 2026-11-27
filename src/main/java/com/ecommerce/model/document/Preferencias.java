package com.ecommerce.model.document;

import org.springframework.data.mongodb.core.mapping.Field;

public record Preferencias(
        String idioma,
        @Field("metodo_pago") String metodoPago,
        boolean notificaciones) {
}
