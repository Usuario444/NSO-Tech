package com.ecommerce.config;

import com.ecommerce.service.respaldo.BloqueoRespaldo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

@Configuration
public class Seguridad {
    @Bean
    SecurityFilterChain filtros(HttpSecurity http, BloqueoRespaldo respaldo) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/", "/admin", "/index.html", "/login.html", "/css/**",
                                "/js/login.js", "/js/api.js", "/js/portada.js", "/api/csrf").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/clientes", "/api/clientes/*", "/api/clientes-info/*",
                                "/api/clientes-info/*/resumen", "/api/clientes-info/*/comentarios", "/api/pedidos",
                                "/api/pedidos/total", "/api/pedidos/actividad", "/api/productos", "/api/productos/conteo",
                                "/api/integracion/*", "/api/integracion/*/pedidos", "/api/respaldos").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/productos", "/api/clientes-info/*/comentarios",
                                "/api/respaldos/exportar", "/api/respaldos/restaurar").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/productos/*", "/api/clientes-info/*/preferencias").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/panel.html", "/clientes.html", "/productos.html",
                                "/pedidos.html", "/feedback.html", "/consulta-integrada.html", "/js/**").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .formLogin(form -> form.loginPage("/login.html").loginProcessingUrl("/login")
                        .defaultSuccessUrl("/panel.html", true).failureUrl("/login.html?error").permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login.html"))
                .addFilterAfter(new EscriturasDuranteRespaldo(respaldo), AuthorizationFilter.class)
                .build();
    }

    @Bean
    PasswordEncoder claves() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService usuarios(@Value("${app.usuario}") String usuario,
                                 @Value("${app.contrasena}") String contrasena, PasswordEncoder claves) {
        if (usuario.isBlank() || contrasena.isBlank()) {
            throw new IllegalArgumentException("Configure APP_USER y APP_PASSWORD antes de iniciar.");
        }
        return new InMemoryUserDetailsManager(User.withUsername(usuario)
                .password(claves.encode(contrasena)).roles("ADMIN").build());
    }
}
