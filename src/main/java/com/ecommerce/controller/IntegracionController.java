package com.ecommerce.controller;

import com.ecommerce.model.dto.ClienteIntegradoDTO;
import com.ecommerce.model.dto.PaginaDTO;
import com.ecommerce.model.dto.PedidoConDetalleDTO;
import com.ecommerce.service.IntegracionService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/integracion")
public class IntegracionController {
    private final IntegracionService integracion;

    public IntegracionController(IntegracionService integracion) {
        this.integracion = integracion;
    }

    @GetMapping("/{idCliente}")
    public ClienteIntegradoDTO consultar(@PathVariable Integer idCliente,
                                         @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int pagina,
                                         @RequestParam(defaultValue = "false") boolean resumen) {
        return integracion.consultar(idCliente, pagina, resumen);
    }

    @GetMapping("/{idCliente}/pedidos")
    public PaginaDTO<PedidoConDetalleDTO> pedidos(
            @PathVariable Integer idCliente,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int pagina) {
        return integracion.historial(idCliente, pagina);
    }
}
