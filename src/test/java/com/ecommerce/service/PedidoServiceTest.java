package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.model.entity.Cliente;
import com.ecommerce.model.entity.Pedido;
import com.ecommerce.repository.jpa.DetallePedidoRepository;
import com.ecommerce.repository.jpa.PedidoRepository;
import com.ecommerce.repository.jpa.ProductoRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class PedidoServiceTest {
    @Test
    void rechazaClienteInexistenteAlFiltrarPedidos() {
        var clientes = mock(ClienteService.class);
        var productos = mock(ProductoRepository.class);
        var pedidos = mock(PedidoRepository.class);
        var detalles = mock(DetallePedidoRepository.class);
        when(clientes.buscar(7001))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "El cliente no existe."));

        var servicio = new PedidoService(clientes, productos, pedidos, detalles);

        assertThatThrownBy(() -> servicio.listar(7001, 0, 20))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
        verify(pedidos, never()).findByIdCliente(eq(7001), any());
    }

    @Test
    void listaSinPedidosCuandoElClienteExistePeroNoHaComprado() {
        var clientes = mock(ClienteService.class);
        var productos = mock(ProductoRepository.class);
        var pedidos = mock(PedidoRepository.class);
        var detalles = mock(DetallePedidoRepository.class);
        when(clientes.buscar(5)).thenReturn(mock(Cliente.class));
        when(pedidos.findByIdCliente(eq(5), any())).thenReturn(new PageImpl<>(List.<Pedido>of()));

        var servicio = new PedidoService(clientes, productos, pedidos, detalles);
        var pagina = servicio.listar(5, 0, 20);

        verify(clientes).buscar(5);
        assertThat(pagina.total()).isZero();
        assertThat(pagina.elementos()).isEmpty();
    }

    @Test
    void listarDeClienteReutilizaValidacionPreviaYListarGeneralNoValidaCliente() {
        var clientes = mock(ClienteService.class);
        var productos = mock(ProductoRepository.class);
        var pedidos = mock(PedidoRepository.class);
        var detalles = mock(DetallePedidoRepository.class);
        when(pedidos.findAll(any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new PageImpl<>(List.<Pedido>of()));
        when(pedidos.findByIdCliente(eq(1), any())).thenReturn(new PageImpl<>(List.<Pedido>of()));

        var servicio = new PedidoService(clientes, productos, pedidos, detalles);
        servicio.listar(null, 0, 20);
        servicio.listarDeCliente(1, 0, 20);

        verify(clientes, never()).buscar(any());
    }
}
