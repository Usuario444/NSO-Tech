package com.ecommerce.service.respaldo;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.sql.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

class BloqueoRespaldoTest {
    @Test
    void capturaExcluyeEscriturasDeOtroHiloYLiberaAlTerminar() throws Exception {
        var bloqueo = new BloqueoRespaldo();
        var captura = bloqueo.capturaDeDatos();
        captura.lock();
        try (var ejecutor = Executors.newSingleThreadExecutor()) {
            assertThat(ejecutor.submit(() -> bloqueo.escrituraDeNegocio().tryLock()).get(2, TimeUnit.SECONDS)).isFalse();
            captura.unlock();
            assertThat(ejecutor.submit(() -> {
                var escritura = bloqueo.escrituraDeNegocio();
                boolean adquirido = escritura.tryLock();
                if (adquirido) escritura.unlock();
                return adquirido;
            }).get(2, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void escriturasSimultaneasImpidenCapturaHastaQueTodasTerminen() throws Exception {
        var bloqueo = new BloqueoRespaldo();
        var escritura = bloqueo.escrituraDeNegocio();
        escritura.lock();
        try (var ejecutor = Executors.newSingleThreadExecutor()) {
            assertThat(ejecutor.submit(() -> {
                var otra = bloqueo.escrituraDeNegocio();
                boolean compartido = otra.tryLock();
                if (compartido) otra.unlock();
                return compartido;
            }).get(2, TimeUnit.SECONDS)).isTrue();
            assertThat(ejecutor.submit(() -> bloqueo.capturaDeDatos().tryLock()).get(2, TimeUnit.SECONDS)).isFalse();
        } finally {
            escritura.unlock();
        }
        var captura = bloqueo.capturaDeDatos();
        assertThat(captura.tryLock()).isTrue();
        captura.unlock();
    }

    @Test
    void bloqueoRemotoRechazaEscrituraYSueltaConexionSinRetenerBloqueoLocal() throws Exception {
        var datos = mock(DataSource.class);
        var conexion = mock(Connection.class);
        var consulta = mock(Statement.class);
        var respuesta = mock(ResultSet.class);
        when(datos.getConnection()).thenReturn(conexion);
        when(conexion.createStatement()).thenReturn(consulta);
        when(consulta.executeQuery("SELECT pg_try_advisory_lock_shared(721904315)")).thenReturn(respuesta);
        when(respuesta.getBoolean(1)).thenReturn(false, true);
        var bloqueo = new BloqueoRespaldo(datos);
        var escritura = bloqueo.escrituraDeNegocio();
        assertThat(escritura.tryLock()).isFalse();
        verify(conexion).close();
        assertThat(escritura.tryLock()).isTrue();
        escritura.unlock();
        verify(consulta).execute("SELECT pg_advisory_unlock_shared(721904315)");
    }

    @Test
    void falloDeCoordinacionFallaCerradoYLimpiaElBloqueoLocal() throws Exception {
        var datos = mock(DataSource.class);
        when(datos.getConnection()).thenThrow(new SQLException("offline"));
        var bloqueo = new BloqueoRespaldo(datos);
        assertThatThrownBy(() -> bloqueo.escrituraDeNegocio().tryLock())
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        try (var ejecutor = Executors.newSingleThreadExecutor()) {
            assertThatThrownBy(() -> ejecutor.submit(() -> bloqueo.capturaDeDatos().tryLock()).get(2, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        }
    }
}
