package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.model.entity.Cliente;
import com.ecommerce.repository.jpa.ClienteRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class ClienteServiceTest {
    @Test
    void preservaConteosYPaginaEnBusquedaConPrefijoNumeral() {
        var repo = mock(ClienteRepository.class);
        when(repo.buscarPorTextoOId(eq("300"), eq(300), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(org.mockito.Mockito.mock(Cliente.class)), PageRequest.of(2, 20), 101));
        var resultado = new ClienteService(repo).listar(" # 300 ", 2, 20);
        assertThat(resultado.total()).isEqualTo(101);
        assertThat(resultado.paginas()).isEqualTo(6);
        assertThat(resultado.pagina()).isEqualTo(2);
        verify(repo).buscarPorTextoOId("300", 300, PageRequest.of(2, 20));
    }

    @Test
    void priorizaCoincidenciaPorIdCuandoElTerminoEsNumerico() {
        var repo = mock(ClienteRepository.class);
        when(repo.buscarPorTextoOId(eq("100"), eq(100), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.<Cliente>of()));

        var servicio = new ClienteService(repo);
        var resultado = servicio.listar("100", 0, 20);

        assertThat(resultado.elementos()).isEmpty();
        verify(repo).buscarPorTextoOId(eq("100"), eq(100), eq(PageRequest.of(0, 20)));
        verify(repo, never()).findByNombreContainingIgnoreCaseOrEmailContainingIgnoreCase(any(), any(), any());
    }

    @Test
    void aceptaPrefijoNumeralAlBuscarPorId() {
        var repo = mock(ClienteRepository.class);
        when(repo.buscarPorTextoOId(eq("300"), eq(300), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.<Cliente>of()));

        var servicio = new ClienteService(repo);
        servicio.listar(" #300 ", 0, 20);

        verify(repo).buscarPorTextoOId(eq("300"), eq(300), eq(PageRequest.of(0, 20)));
    }

    @Test
    void usaBusquedaDeTextoParaNombresYNumerosFueraDeRango() {
        var repo = mock(ClienteRepository.class);
        when(repo.findByNombreContainingIgnoreCaseOrEmailContainingIgnoreCase(any(), any(), any()))
                .thenReturn(new PageImpl<>(List.<Cliente>of()));

        var servicio = new ClienteService(repo);
        servicio.listar("Paula", 0, 20);
        servicio.listar("999999999999999", 0, 20);

        verify(repo).findByNombreContainingIgnoreCaseOrEmailContainingIgnoreCase(eq("Paula"), eq("Paula"), any());
        verify(repo).findByNombreContainingIgnoreCaseOrEmailContainingIgnoreCase(
                eq("999999999999999"), eq("999999999999999"), any());
        verify(repo, never()).buscarPorTextoOId(any(), any(), any());
    }
}
