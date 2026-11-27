package com.ecommerce.controller;

import com.ecommerce.model.dto.ClienteDTO;
import com.ecommerce.service.AccesoClienteService;
import com.ecommerce.service.ClienteService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clientes")
public class ClienteController {
    private final ClienteService clientes;
    private final AccesoClienteService accesos;

    public ClienteController(ClienteService clientes, AccesoClienteService accesos) {
        this.clientes = clientes;
        this.accesos = accesos;
    }

    @GetMapping
    public List<ClienteDTO> listar() {
        return clientes.listar();
    }

    @GetMapping("/{idCliente}")
    public ClienteDTO ver(@PathVariable Integer idCliente) {
        return ClienteDTO.desde(clientes.buscar(idCliente));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClienteDTO crear(@Valid @RequestBody ClienteDTO.Solicitud solicitud) {
        return clientes.crear(solicitud);
    }

    @PutMapping("/{idCliente}")
    public ClienteDTO actualizar(@PathVariable Integer idCliente, @Valid @RequestBody ClienteDTO.Solicitud solicitud) {
        return clientes.actualizar(idCliente, solicitud);
    }

    @PostMapping("/{idCliente}/acceso")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void habilitarAcceso(@PathVariable Integer idCliente, @Valid @RequestBody Acceso solicitud) {
        accesos.habilitar(idCliente, solicitud.clave());
    }

    public record Acceso(
            @NotBlank(message = "Ingresa una contraseña.")
            @Size(min = 12, max = 72, message = "La contraseña debe tener entre 12 y 72 caracteres.") String clave) {
    }

    @DeleteMapping("/{idCliente}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Integer idCliente) {
        clientes.eliminar(idCliente);
    }
}
