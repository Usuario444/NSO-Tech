package com.ecommerce.controller;

import com.ecommerce.model.dto.ClienteInfoDTO;
import com.ecommerce.service.ClienteInfoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clientes-info/{idCliente}")
public class ClienteInfoController {
    private final ClienteInfoService perfiles;

    public ClienteInfoController(ClienteInfoService perfiles) {
        this.perfiles = perfiles;
    }

    @GetMapping
    public ClienteInfoDTO consultar(@PathVariable Integer idCliente) {
        return perfiles.obtener(idCliente);
    }

}
