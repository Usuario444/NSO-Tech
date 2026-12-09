package com.ecommerce.model.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ValidacionSolicitudesTest {
    @Test
    void validaNombresComercialesYPrecios() {
        try (var fabrica = Validation.buildDefaultValidatorFactory()) {
            var validador = fabrica.getValidator();
            assertThat(validador.validate(new ProductoDTO.Solicitud("USB 3.0", new BigDecimal("12.50")))).isEmpty();
            assertThat(validador.validate(new ProductoDTO.Solicitud("1234", new BigDecimal("12.501"))))
                    .extracting(error -> error.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("nombre", "precio");
            assertThat(validador.validate(new ProductoDTO.Solicitud("USB", new BigDecimal("-1.00")))).hasSize(1);
        }
    }
}
