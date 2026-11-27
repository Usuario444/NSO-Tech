package com.ecommerce.controller;

import com.ecommerce.model.dto.ClienteIntegradoDTO;
import com.ecommerce.service.IntegracionService;
import org.springframework.web.bind.annotation.GetMapping;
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
    public ClienteIntegradoDTO consultar(@PathVariable Integer idCliente) {
        return integracion.consultar(idCliente);
    }
}
