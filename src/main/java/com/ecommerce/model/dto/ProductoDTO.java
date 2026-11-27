package com.ecommerce.model.dto;

import com.ecommerce.model.entity.Producto;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ProductoDTO(Integer idProducto, String nombre, BigDecimal precio) {
    public static ProductoDTO desde(Producto producto) {
        return new ProductoDTO(producto.getIdProducto(), producto.getNombre(), producto.getPrecio());
    }

    public record Solicitud(
            @NotBlank(message = "Ingresa el nombre del producto.")
            @Size(max = 100, message = "El nombre del producto puede tener hasta 100 caracteres.")
            @Pattern(regexp = "[^\\p{Cc}]*\\p{L}[^\\p{Cc}]*",
                    message = "El nombre del producto debe incluir al menos una letra.")
            String nombre,
            @NotNull(message = "Ingresa el precio del producto.")
            @DecimalMin(value = "0.00", message = "El precio no puede ser negativo.")
            @Digits(integer = 8, fraction = 2, message = "Ingresa un precio con hasta dos decimales y un máximo de S/ 99 999 999.99.")
            BigDecimal precio) {
    }
}
