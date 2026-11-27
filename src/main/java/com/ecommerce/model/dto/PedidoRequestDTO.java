package com.ecommerce.model.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record PedidoRequestDTO(
        @NotNull(message = "Selecciona un cliente.") @Positive(message = "Selecciona un cliente válido.") Integer idCliente,
        @NotEmpty(message = "Agrega al menos un producto.")
        @Size(max = 50, message = "Puedes agregar hasta 50 productos por pedido.")
        List<@NotNull(message = "Cada línea debe tener un producto y una cantidad.") @Valid Linea> detalles) {
    public record Linea(
            @NotNull(message = "Selecciona un producto.") @Positive(message = "Selecciona un producto válido.") Integer idProducto,
            @NotNull(message = "Ingresa la cantidad.") @Positive(message = "La cantidad debe ser mayor que cero.") Integer cantidad) {
    }
}
