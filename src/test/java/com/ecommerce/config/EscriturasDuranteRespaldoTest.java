package com.ecommerce.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ecommerce.service.respaldo.BloqueoRespaldo;
import java.util.concurrent.locks.Lock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.*;

class EscriturasDuranteRespaldoTest {
    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    void protegeCualquierMutacionDeNegocioConContexto(String metodo) throws Exception {
        var bloqueo = mock(BloqueoRespaldo.class);
        var lock = mock(Lock.class);
        when(bloqueo.escrituraDeNegocio()).thenReturn(lock);
        var solicitud = new MockHttpServletRequest(metodo, "/app/api/recurso-futuro/1");
        solicitud.setContextPath("/app");
        var respuesta = new MockHttpServletResponse();
        var cadena = new MockFilterChain();
        new EscriturasDuranteRespaldo(bloqueo).doFilter(solicitud, respuesta, cadena);
        assertThat(respuesta.getStatus()).isEqualTo(409);
        assertThat(respuesta.getContentAsString()).contains("RESPALDO_EN_CURSO");
        assertThat(cadena.getRequest()).isNull();
    }

    @Test
    void lecturasSesionYOperacionDeRespaldoNoSeBloqueanComoNegocio() throws Exception {
        var bloqueo = mock(BloqueoRespaldo.class);
        var filtro = new EscriturasDuranteRespaldo(bloqueo);
        for (var solicitud : java.util.List.of(new MockHttpServletRequest("GET", "/api/productos"),
                new MockHttpServletRequest("POST", "/logout"),
                new MockHttpServletRequest("POST", "/api/respaldos/restaurar"))) {
            var cadena = new MockFilterChain();
            filtro.doFilter(solicitud, new MockHttpServletResponse(), cadena);
            assertThat(cadena.getRequest()).isSameAs(solicitud);
        }
        verifyNoInteractions(bloqueo);
    }
}
