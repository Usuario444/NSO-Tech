package com.ecommerce.service.respaldo;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.mongodb.client.*;
import java.io.*;
import java.nio.file.*;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class RespaldoServiceTest {
    private static final String CLAVE = "clave-offline-larga-para-respaldo-de-pruebas";
    private static final Map<String, Long> CONTEOS = Map.of("clientes", 1L, "productos", 2L, "pedidos", 3L, "detalle_pedido", 4L);
    @TempDir Path carpeta;
    private PostgresRespaldo postgres;
    private MongoRespaldo mongo;
    private MongoClient cliente;
    private MongoDatabase destino;
    private ClientSession sesion;
    private RespaldoService servicio;
    private byte[] zip;

    @BeforeEach
    void preparar() throws IOException {
        postgres = mock(PostgresRespaldo.class);
        mongo = mock(MongoRespaldo.class);
        cliente = mock(MongoClient.class);
        destino = mock(MongoDatabase.class);
        sesion = mock(ClientSession.class);
        when(mongo.conectar(anyString())).thenReturn(cliente);
        when(cliente.getDatabase("ecommerce_db")).thenReturn(destino);
        when(cliente.startSession()).thenReturn(sesion);
        when(destino.getName()).thenReturn("ecommerce_db");
        when(postgres.estadoNube(any())).thenReturn(PostgresRespaldo.EstadoNube.VACIO);
        when(postgres.restauracionConfirmada(any(), anyString())).thenReturn(null);
        when(mongo.restauracionConfirmada(eq(destino), any(), anyString())).thenReturn(null);
        when(postgres.restaurarNube(any(), any(), anyString())).thenReturn(CONTEOS);
        when(mongo.restaurarEnTransaccion(any(), eq(destino), eq(sesion))).thenReturn(2L);
        servicio = spy(new RespaldoService(postgres, mongo, new BloqueoRespaldo(), CLAVE,
                "mongodb://127.0.0.1:1/ecommerce_db", "mongodb://127.0.0.1:1/ecommerce_db"));
        doReturn(new RespaldoService.Disponibilidad(true, true)).when(servicio).disponibilidad();
        servicio.configurarMantenimiento(true);
        Files.writeString(carpeta.resolve(ArchivoRespaldo.POSTGRES), "respaldo sql");
        Files.writeString(carpeta.resolve(ArchivoRespaldo.MONGO), "{\"_id\":1}\n{\"_id\":2}\n");
        zip = Files.readAllBytes(ArchivoRespaldo.empaquetar(carpeta, CLAVE));
    }

    private RespaldoService.Resultado restaurar() {
        return servicio.restaurar(new ByteArrayInputStream(zip));
    }

    @Test
    void restauraDosDestinosVaciosConMarcaEnAmbasTransacciones() throws IOException {
        var resultado = restaurar();
        assertThat(resultado.postgres()).isEqualTo(CONTEOS);
        assertThat(resultado.perfilesMongo()).isEqualTo(2L);
        String huella = ArchivoRespaldo.huella(carpeta);
        verify(postgres).restaurarNube(any(), eq(PostgresRespaldo.EstadoNube.VACIO), eq(huella));
        verify(mongo).registrarRestauracion(destino, sesion, huella, 2L);
        verify(mongo).confirmar(sesion);
    }

    @Test
    void reanudaSoloMongoTrasUnFalloDeConfirmacion() throws IOException {
        when(postgres.restauracionConfirmada(any(), anyString())).thenReturn(null).thenReturn(CONTEOS);
        doThrow(new IllegalStateException("commit incierto")).doNothing().when(mongo).confirmar(sesion);
        assertThatThrownBy(this::restaurar).isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        when(postgres.estadoNube(any())).thenReturn(PostgresRespaldo.EstadoNube.OCUPADO);
        assertThat(restaurar().postgres()).isEqualTo(CONTEOS);
        verify(postgres, times(1)).restaurarNube(any(), any(), anyString());
        verify(mongo, times(2)).restaurarEnTransaccion(any(), eq(destino), eq(sesion));
        verify(sesion, times(2)).close();
    }

    @Test
    void verificaCommitMongoInciertoAntesDeDeclararExito() throws IOException {
        when(mongo.restauracionConfirmada(eq(destino), any(), anyString())).thenReturn(null, 2L);
        doThrow(new IllegalStateException("respuesta perdida")).when(mongo).confirmar(sesion);
        assertThat(restaurar().perfilesMongo()).isEqualTo(2L);
        verify(mongo, times(2)).restauracionConfirmada(eq(destino), any(), anyString());
    }

    @Test
    void resuelveConfirmacionPostgresInciertaMedianteMarcaAtomica() throws IOException {
        when(postgres.restaurarNube(any(), any(), anyString())).thenThrow(new IOException("respuesta perdida"));
        when(postgres.restauracionConfirmada(any(), anyString())).thenReturn(null).thenReturn(CONTEOS);
        assertThat(restaurar().postgres()).isEqualTo(CONTEOS);
        verify(mongo).confirmar(sesion);
    }

    @Test
    void unReintentoCompletadoSoloVerificaNoReinserta() throws IOException {
        when(postgres.restauracionConfirmada(any(), anyString())).thenReturn(CONTEOS);
        when(postgres.estadoNube(any())).thenReturn(PostgresRespaldo.EstadoNube.OCUPADO);
        when(mongo.restauracionConfirmada(eq(destino), any(), anyString())).thenReturn(2L);
        assertThat(restaurar().perfilesMongo()).isEqualTo(2L);
        verify(postgres, never()).restaurarNube(any(), any(), anyString());
        verify(mongo, never()).restaurarEnTransaccion(any(), any(), any());
        verify(cliente, never()).startSession();
    }

    @Test
    void rechazaDestinosOcupadosSinUnaMarcaDelRespaldo() throws IOException {
        when(postgres.estadoNube(any())).thenReturn(PostgresRespaldo.EstadoNube.OCUPADO);
        assertThatThrownBy(this::restaurar).isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(postgres, never()).restaurarNube(any(), any(), anyString());
        verify(mongo, never()).restaurarEnTransaccion(any(), any(), any());
    }

    @Test
    void rechazaAtlasOcupadoYSupabaseVacio() throws IOException {
        when(mongo.tieneDocumentos(destino)).thenReturn(true);
        assertThatThrownBy(this::restaurar).isInstanceOf(ResponseStatusException.class);
        verify(postgres, never()).restaurarNube(any(), any(), anyString());
        verify(cliente, never()).startSession();
    }

    @Test
    void marcaDeOtroRespaldoODatosAlteradosNoPermitenEscrituras() throws IOException {
        when(postgres.restauracionConfirmada(any(), anyString())).thenThrow(new IOException("huella diferente"));
        assertThatThrownBy(this::restaurar).isInstanceOf(ResponseStatusException.class);
        verify(postgres, never()).restaurarNube(any(), any(), anyString());
        verify(mongo, never()).restaurarEnTransaccion(any(), any(), any());
    }

    @Test
    void noConfirmaMongoSiPostgresNoSePudoConfirmar() throws IOException {
        when(postgres.restaurarNube(any(), any(), anyString())).thenThrow(new IOException("sin commit"));
        assertThatThrownBy(this::restaurar).isInstanceOf(ResponseStatusException.class);
        verify(mongo, never()).confirmar(any());
        verify(sesion).close();
    }

    @Test
    void requiereVentanaDeMantenimientoConfirmadaAntesDeConectar() {
        servicio.configurarMantenimiento(false);
        assertThatThrownBy(this::restaurar).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(postgres, mongo);
    }

    @Test
    void rechazaZipInvalidoSinConectar() {
        assertThatThrownBy(() -> servicio.restaurar(new ByteArrayInputStream(new byte[0])))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(postgres, mongo);
    }
}
