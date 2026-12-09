package com.ecommerce.model.dto;

import com.ecommerce.model.entity.Cliente;
import java.time.LocalDate;

public record ClienteDTO(Integer idCliente, String nombre, String email, String telefono,
                         LocalDate fechaRegistro) {
    public static ClienteDTO desde(Cliente cliente) {
        return new ClienteDTO(cliente.getIdCliente(), cliente.getNombre(), cliente.getEmail(),
                cliente.getTelefono(), cliente.getFechaRegistro());
    }
}
