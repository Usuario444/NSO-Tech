package com.ecommerce.config;

import com.ecommerce.service.respaldo.BloqueoRespaldo;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

final class EscriturasDuranteRespaldo extends OncePerRequestFilter {
    private final BloqueoRespaldo bloqueo;

    EscriturasDuranteRespaldo(BloqueoRespaldo bloqueo) {
        this.bloqueo = bloqueo;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest solicitud) {
        String metodo = solicitud.getMethod();
        String ruta = solicitud.getRequestURI().substring(solicitud.getContextPath().length());
        return !(java.util.Set.of("POST", "PUT", "PATCH", "DELETE").contains(metodo)
                && ruta.startsWith("/api/") && !ruta.startsWith("/api/respaldos/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest solicitud, HttpServletResponse respuesta, FilterChain cadena)
            throws IOException, ServletException {
        var escritura = bloqueo.escrituraDeNegocio();
        if (!escritura.tryLock()) {
            respuesta.setStatus(HttpServletResponse.SC_CONFLICT);
            respuesta.setContentType("application/problem+json");
            respuesta.setCharacterEncoding("UTF-8");
            respuesta.getWriter().write("""
                {"status":409,"codigo":"RESPALDO_EN_CURSO","detail":"Hay un respaldo en curso. Espera a que termine y vuelve a guardar."}
                """);
            return;
        }
        try {
            cadena.doFilter(solicitud, respuesta);
        } finally {
            escritura.unlock();
        }
    }
}
