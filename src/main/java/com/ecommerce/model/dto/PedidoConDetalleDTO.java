package com.ecommerce.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PedidoConDetalleDTO(Integer idPedido, Integer idCliente, LocalDate fechaPedido,
                                 BigDecimal total, List<Detalle> detalles) {
    public record Detalle(Integer idDetalle, Integer idProducto, String producto, int cantidad,
                          BigDecimal precioUnitario, BigDecimal subtotal) {
    }
}
