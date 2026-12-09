package com.ecommerce.controller;

import com.ecommerce.model.dto.PedidoConDetalleDTO;
import com.ecommerce.model.dto.ActividadPedidoDTO;
import com.ecommerce.model.dto.PaginaDTO;
import com.ecommerce.service.PedidoService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PedidoController {
    private final PedidoService pedidos;

    public PedidoController(PedidoService pedidos) {
        this.pedidos = pedidos;
    }

    @GetMapping("/pedidos")
    public PaginaDTO<PedidoConDetalleDTO> pedidos(@RequestParam(required = false) @Min(1) Integer idCliente,
                                                  @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int pagina,
                                                  @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limite) {
        return pedidos.listar(idCliente, pagina, limite);
    }

    @GetMapping("/pedidos/total")
    public BigDecimal total() {
        return pedidos.sumarImportes(null);
    }

    @GetMapping("/pedidos/actividad")
    public PaginaDTO<ActividadPedidoDTO> actividad() {
        return pedidos.actividadReciente();
    }
}
