package com.ecommerce.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.ecommerce.model.dto.ProductoDTO;
import com.ecommerce.model.entity.Producto;
import com.ecommerce.repository.jpa.ProductoRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class ProductoServiceTest {
    @Test
    void crearNormalizaNombreSinPerderPrecisionMonetaria() {
        var repo = mock(ProductoRepository.class);
        when(repo.save(any())).thenAnswer(invocacion -> invocacion.getArgument(0));
        var resultado = new ProductoService(repo).crear(new ProductoDTO.Solicitud("  Pantalla  ", new BigDecimal("12.30")));
        assertThat(resultado.nombre()).isEqualTo("Pantalla");
        assertThat(resultado.precio()).isEqualByComparingTo("12.30");
        var captor = ArgumentCaptor.forClass(Producto.class);
        verify(repo).save(captor.capture());
        assertThat(captor.getValue().getNombre()).isEqualTo("Pantalla");
    }

    @Test
    void actualizarExisteOMantiene404() {
        var repo = mock(ProductoRepository.class);
        var producto = new Producto("Original", BigDecimal.ONE);
        when(repo.findById(4)).thenReturn(Optional.of(producto));
        when(repo.findById(404)).thenReturn(Optional.empty());
        var servicio = new ProductoService(repo);
        assertThat(servicio.actualizar(4, new ProductoDTO.Solicitud(" Nuevo ", BigDecimal.TEN)).nombre()).isEqualTo("Nuevo");
        assertThat(producto.getPrecio()).isEqualByComparingTo("10");
        assertThatThrownBy(() -> servicio.actualizar(404, new ProductoDTO.Solicitud("Nuevo", BigDecimal.TEN)))
                .isInstanceOf(ResponseStatusException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void conteoNoDescargaElCatalogoYListadoRespetaOrdenDelRepositorio() {
        var repo = mock(ProductoRepository.class);
        when(repo.count()).thenReturn(45000L);
        var servicio = new ProductoService(repo);
        assertThat(servicio.contar()).isEqualTo(45000);
        verify(repo, never()).findAllByOrderByNombreAscIdProductoAsc();
        when(repo.findAllByOrderByNombreAscIdProductoAsc()).thenReturn(List.of(
                new Producto("Á", BigDecimal.ONE), new Producto("B", BigDecimal.TEN)));
        assertThat(servicio.listar()).extracting(ProductoDTO::nombre).containsExactly("Á", "B");
    }
}
