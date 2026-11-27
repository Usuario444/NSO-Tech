package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ecommerce.model.dto.PedidoRequestDTO;
import com.ecommerce.model.entity.DetallePedido;
import com.ecommerce.model.entity.Pedido;
import com.ecommerce.model.entity.Producto;
import com.ecommerce.repository.jpa.DetallePedidoRepository;
import com.ecommerce.repository.jpa.PedidoRepository;
import com.ecommerce.repository.jpa.ProductoRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class PedidoServiceTest {
    private final ClienteService clientes = mock(ClienteService.class);
    private final ProductoRepository productos = mock(ProductoRepository.class);
    private final PedidoRepository pedidos = mock(PedidoRepository.class);
    private final DetallePedidoRepository detalles = mock(DetallePedidoRepository.class);
    private final PedidoService servicio = new PedidoService(clientes, productos, pedidos, detalles);

    @Test
    void calculaConPreciosDeCatalogoYConservaElPrecioHistorico() {
        when(productos.findAllById(List.of(7, 8))).thenReturn(List.of(
                producto(7, "0.10"), producto(8, "0.29")));
        when(pedidos.save(any(Pedido.class))).thenAnswer(invocacion -> {
            Pedido pedido = invocacion.getArgument(0);
            ReflectionTestUtils.setField(pedido, "idPedido", 22);
            return pedido;
        });
        when(detalles.saveAll(anyList())).thenAnswer(invocacion -> invocacion.getArgument(0));

        var resultado = servicio.crear(new PedidoRequestDTO(1, List.of(
                new PedidoRequestDTO.Linea(7, 3), new PedidoRequestDTO.Linea(8, 2))));

        assertThat(resultado.total()).isEqualByComparingTo("0.88");
        assertThat(resultado.detalles()).extracting(item -> item.subtotal().toPlainString())
                .containsExactly("0.30", "0.58");
        assertThat(resultado.detalles()).extracting(item -> item.precioUnitario().toPlainString())
                .containsExactly("0.10", "0.29");
    }

    @Test
    void rechazaImporteQueNoCabeEnSqlAntesDeGuardar() {
        when(productos.findAllById(List.of(7))).thenReturn(List.of(producto(7, "99999999.99")));
        var solicitud = new PedidoRequestDTO(1, List.of(new PedidoRequestDTO.Linea(7, 2)));

        assertThatThrownBy(() -> servicio.crear(solicitud))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("importe máximo");
        verifyNoInteractions(pedidos, detalles);
    }

    @Test
    void rechazaProductoRepetidoAntesDeGuardar() {
        var solicitud = new PedidoRequestDTO(1, List.of(
                new PedidoRequestDTO.Linea(7, 1), new PedidoRequestDTO.Linea(7, 2)));

        assertThatThrownBy(() -> servicio.crear(solicitud))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("una sola línea");
        verifyNoInteractions(productos, pedidos, detalles);
    }

    private static Producto producto(int id, String precio) {
        Producto producto = new Producto("Artículo " + id, new BigDecimal(precio));
        ReflectionTestUtils.setField(producto, "idProducto", id);
        return producto;
    }
}
