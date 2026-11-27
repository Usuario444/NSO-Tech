package com.ecommerce.model.dto;

import com.ecommerce.model.entity.Cliente;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record ClienteDTO(Integer idCliente, String nombre, String email, String telefono,
                         LocalDate fechaRegistro) {
    public static ClienteDTO desde(Cliente cliente) {
        return new ClienteDTO(cliente.getIdCliente(), cliente.getNombre(), cliente.getEmail(),
                cliente.getTelefono(), cliente.getFechaRegistro());
    }

    public record Solicitud(
            @NotBlank(message = "Ingresa el nombre del cliente.")
            @Size(max = 150, message = "El nombre puede tener hasta 150 caracteres.")
            @Pattern(regexp = "\\p{L}[\\p{L}\\p{M}]*\\.?(?:(?: +|['’\\-])\\p{L}[\\p{L}\\p{M}]*\\.?)*",
                    message = "El nombre del cliente debe contener letras y puede llevar espacios, guiones, apóstrofos o puntos de iniciales.")
            String nombre,
            @NotBlank(message = "Ingresa el correo del cliente.")
            @Email(regexp = "[^@]+@[^@\\s.]+(?:\\.[^@\\s.]+)+",
                    message = "Ingresa un correo con un dominio completo, como nombre@ejemplo.com.")
            @Size(max = 150, message = "El correo puede tener hasta 150 caracteres.")
            String email,
            @Size(max = 20, message = "El teléfono puede tener hasta 20 caracteres.")
            @Pattern(regexp = "(?:|(?=(?:[^0-9]*[0-9]){7,15}[^0-9]*$)\\+?(?:(?:[0-9]+[ -]?)?\\([0-9]+\\)[ -]?)?[0-9]+(?:[ -][0-9]+)*)",
                    message = "Ingresa un teléfono de 7 a 15 dígitos o deja el campo vacío.")
            String telefono) {
        public Solicitud {
            nombre = nombre == null ? null : nombre.strip();
            email = email == null ? null : email.strip();
            telefono = telefono == null ? null : telefono.strip();
        }
    }
}
