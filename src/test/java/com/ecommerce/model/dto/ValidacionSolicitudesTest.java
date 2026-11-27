package com.ecommerce.model.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ValidacionSolicitudesTest {
    @Test
    void rechazaLosTresDatosInvalidosDelCliente() {
        try (var fabrica = Validation.buildDefaultValidatorFactory()) {
            var validador = fabrica.getValidator();
            var invalido = new ClienteDTO.Solicitud("1234", "123@123", "123");

            assertThat(validador.validate(invalido))
                    .extracting(error -> error.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("nombre", "email", "telefono");
            assertThat(validador.validate(new ClienteDTO.Solicitud("Ana2 Torres", "ana@example.com", "abcdefghi")))
                    .extracting(error -> error.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("nombre", "telefono");
        }
    }

    @Test
    void aceptaNombresCompuestosCorreosConNumerosYTelefonosOpcionales() {
        try (var fabrica = Validation.buildDefaultValidatorFactory()) {
            var validador = fabrica.getValidator();
            for (String telefono : List.of("", "987654321", "(01) 234-5678", "+51 987 654 321")) {
                assertThat(validador.validate(new ClienteDTO.Solicitud(
                        " María-José O’Connor ", "maria.23+ventas@example.com", telefono))).isEmpty();
            }
            assertThat(validador.validate(new ClienteDTO.Solicitud("Ana M. Torres", "ana@example.com", null))).isEmpty();
        }
    }

    @Test
    void validaNombresComercialesPreciosCantidadesYPreferencias() {
        try (var fabrica = Validation.buildDefaultValidatorFactory()) {
            var validador = fabrica.getValidator();
            assertThat(validador.validate(new ProductoDTO.Solicitud("USB 3.0", new BigDecimal("12.50")))).isEmpty();
            assertThat(validador.validate(new ProductoDTO.Solicitud("1234", new BigDecimal("12.501"))))
                    .extracting(error -> error.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("nombre", "precio");
            assertThat(validador.validate(new ProductoDTO.Solicitud("USB", new BigDecimal("-1.00")))).hasSize(1);
            assertThat(validador.validate(new PedidoRequestDTO(1, List.of(new PedidoRequestDTO.Linea(2, 0)))))
                    .extracting(ConstraintViolation::getPropertyPath)
                    .singleElement().hasToString("detalles[0].cantidad");
            assertThat(validador.validate(new ClienteInfoDTO.PreferenciasSolicitud("ES-PE", "Tarjeta", false))).isEmpty();
            assertThat(validador.validate(new ClienteInfoDTO.PreferenciasSolicitud("123", "456", null)))
                    .extracting(error -> error.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("idioma", "metodoPago", "notificaciones");
        }
    }
}
