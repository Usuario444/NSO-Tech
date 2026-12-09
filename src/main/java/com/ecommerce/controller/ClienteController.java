package com.ecommerce.controller;

import com.ecommerce.model.dto.ClienteDTO;
import com.ecommerce.service.ClienteService;
import com.ecommerce.model.dto.PaginaDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clientes")
public class ClienteController {
    private final ClienteService clientes;

    public ClienteController(ClienteService clientes) {
        this.clientes = clientes;
    }

    @GetMapping
    public PaginaDTO<ClienteDTO> listar(@RequestParam(defaultValue = "") @Size(max = 120) String buscar,
                                       @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int pagina,
                                       @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limite) {
        return clientes.listar(buscar, pagina, limite);
    }

    @GetMapping("/{idCliente}")
    public ClienteDTO ver(@PathVariable Integer idCliente) {
        return ClienteDTO.desde(clientes.buscar(idCliente));
    }

}
