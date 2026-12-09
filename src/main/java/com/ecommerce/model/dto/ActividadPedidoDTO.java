package com.ecommerce.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ActividadPedidoDTO(Integer idPedido, Integer idCliente, LocalDate fechaPedido, BigDecimal total) {}
