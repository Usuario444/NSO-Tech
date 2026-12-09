package com.ecommerce.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.ecommerce.model.document.*;
import com.ecommerce.model.dto.*;
import com.ecommerce.model.entity.Cliente;
import com.ecommerce.repository.jpa.*;
import com.ecommerce.repository.mongo.ClienteInfoRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ServiciosConsultaTest {
    @Test
    void paginarHistorialSoloConsultaSqlYValidaCliente() {
        var clientes = mock(ClienteService.class);
        var repo = mock(PedidoRepository.class);
        when(repo.findByIdCliente(eq(15), any())).thenReturn(new PageImpl<>(List.of()));
        var pedidos = new PedidoService(clientes, mock(ProductoRepository.class), repo, mock(DetallePedidoRepository.class));
        var perfiles = mock(ClienteInfoService.class);
        var servicio = new IntegracionService(clientes, pedidos, perfiles);
        assertThat(servicio.historial(15, 2).elementos()).isEmpty();
        verify(clientes).buscar(15);
        verifyNoInteractions(perfiles);
        when(clientes.buscar(404)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> servicio.historial(404, 0)).isInstanceOf(ResponseStatusException.class);
        verify(repo, never()).findByIdCliente(eq(404), any());
    }

    @Test
    void consultaIntegradaConservaPerfilCompletoYOfreceResumenSeparado() {
        var clientes = mock(ClienteService.class);
        var cliente = mock(Cliente.class);
        when(clientes.buscar(8)).thenReturn(cliente);
        when(cliente.getIdCliente()).thenReturn(8);
        var pedidos = mock(PedidoService.class);
        var pagina = new PaginaDTO<PedidoConDetalleDTO>(List.of(), 0, 0, 0);
        when(pedidos.listarDeCliente(8, 0, 20)).thenReturn(pagina);
        when(pedidos.sumarImportes(8)).thenReturn(new BigDecimal("99.50"));
        var perfiles = mock(ClienteInfoService.class);
        var comentario = new Comentario("Conservar", Instant.parse("2026-01-01T00:00:00Z"));
        when(perfiles.consultarPerfil(8)).thenReturn(new ClienteInfoDTO(8, true, List.of(comentario), null));
        when(perfiles.resumen(8)).thenReturn(new ClienteInfoDTO(8, true, List.of(), null));
        var servicio = new IntegracionService(clientes, pedidos, perfiles);
        assertThat(servicio.consultar(8, 0).comentarios()).containsExactly(comentario);
        var resumen = servicio.consultar(8, 0, true);
        assertThat(resumen.comentarios()).isEmpty();
        assertThat(resumen.totalHistoricoComprado()).isEqualByComparingTo("99.50");
        assertThat(resumen.perfilMongoDisponible()).isTrue();
    }

    @Test
    void consultaIntegradaInexistenteNoConsultaMongoNiPedidos() {
        var clientes = mock(ClienteService.class);
        when(clientes.buscar(55)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
        var pedidos = mock(PedidoService.class);
        var perfiles = mock(ClienteInfoService.class);
        assertThatThrownBy(() -> new IntegracionService(clientes, pedidos, perfiles).consultar(55, 0))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(pedidos, perfiles);
    }

    @Test
    void perfilVacioYComentariosPaginadosConservanLaValidacionDelCliente() {
        var clientes = mock(ClienteService.class);
        var repo = mock(ClienteInfoRepository.class);
        when(repo.resumen(7)).thenReturn(Optional.empty());
        var pagina = new PaginaDTO<Comentario>(List.of(new Comentario("Antiguo", Instant.EPOCH)), 3, 4, 61);
        when(repo.comentarios(7, 3, 20)).thenReturn(pagina);
        var servicio = new ClienteInfoService(clientes, repo);
        assertThat(servicio.resumen(7)).isEqualTo(ClienteInfoDTO.sinPerfil(7));
        assertThat(servicio.comentarios(7, 3, 20)).isEqualTo(pagina);
        verify(clientes, times(2)).buscar(7);
        when(clientes.buscar(404)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> servicio.registrarComentario(404, "Texto")).isInstanceOf(ResponseStatusException.class);
        verify(repo, never()).agregarComentario(eq(404), any());
    }

    @Test
    void actividadNoCargaDetallesNiCatalogo() {
        var repo = mock(PedidoRepository.class);
        var catalogo = mock(ProductoRepository.class);
        var detalles = mock(DetallePedidoRepository.class);
        var clientes = mock(ClienteService.class);
        var elemento = new ActividadPedidoDTO(9, 3, java.time.LocalDate.of(2026, 1, 1), BigDecimal.TEN);
        when(repo.actividad(any())).thenReturn(new PageImpl<>(List.of(elemento),
                org.springframework.data.domain.PageRequest.of(0, 8), 45000));
        var servicio = new PedidoService(clientes, catalogo, repo, detalles);
        assertThat(servicio.actividadReciente().total()).isEqualTo(45000);
        assertThat(servicio.actividadReciente().elementos()).containsExactly(elemento);
        verifyNoInteractions(catalogo, detalles, clientes);
    }
}
