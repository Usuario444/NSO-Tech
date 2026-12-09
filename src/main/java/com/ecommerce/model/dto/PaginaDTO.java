package com.ecommerce.model.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record PaginaDTO<T>(List<T> elementos, int pagina, int paginas, long total) {
    public static <T> PaginaDTO<T> desde(Page<T> pagina) {
        return new PaginaDTO<>(pagina.getContent(), pagina.getNumber(), pagina.getTotalPages(),
                pagina.getTotalElements());
    }
}
