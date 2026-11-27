package com.ecommerce.config;

import com.ecommerce.service.AccesoClienteService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

@Configuration
public class Seguridad {
    @Bean
    SecurityFilterChain filtros(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/", "/admin", "/cliente", "/index.html", "/login.html", "/portal/index.html",
                                "/portal/ingresar.html", "/css/**", "/js/login.js", "/js/api.js", "/js/portada.js",
                                "/api/csrf").permitAll()
                        .requestMatchers(HttpMethod.GET, "/portal/perfil.html", "/portal/perfil.js",
                                "/api/mi-perfil", "/api/mi-perfil/pedidos").hasRole("CLIENTE")
                        .requestMatchers(HttpMethod.POST, "/api/mi-perfil/comentarios").hasRole("CLIENTE")
                        .requestMatchers(HttpMethod.PUT, "/api/mi-perfil/preferencias").hasRole("CLIENTE")
                        .requestMatchers(HttpMethod.GET, "/api/clientes-info/*").hasRole("ADMIN")
                        .requestMatchers("/api/clientes", "/api/clientes/**", "/api/productos", "/api/productos/**",
                                "/api/pedidos", "/api/integracion/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/panel.html", "/clientes.html",
                                "/cliente-nuevo.html", "/cliente-editar.html", "/cliente-eliminar.html", "/productos.html",
                                "/pedidos.html", "/feedback.html", "/consulta-integrada.html", "/js/**").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .exceptionHandling(errores -> errores.defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint("/portal/ingresar.html"),
                        PathPatternRequestMatcher.withDefaults().matcher("/portal/perfil.html")))
                .formLogin(form -> form.loginPage("/login.html").loginProcessingUrl("/login")
                        .successHandler((solicitud, respuesta, usuario) -> respuesta.sendRedirect(solicitud.getContextPath()
                                + (esCliente(usuario.getPrincipal()) ? "/portal/perfil.html" : "/panel.html")))
                        .failureHandler((solicitud, respuesta, error) -> respuesta.sendRedirect(solicitud.getContextPath()
                                + ("cliente".equals(solicitud.getParameter("portal")) ? "/portal/ingresar.html?error" : "/login.html?error")))
                        .permitAll())
                .logout(logout -> logout.logoutSuccessHandler((solicitud, respuesta, usuario) ->
                        respuesta.sendRedirect(solicitud.getContextPath()
                                + (usuario != null && esCliente(usuario.getPrincipal()) ? "/portal/ingresar.html" : "/login.html"))))
                .httpBasic(Customizer.withDefaults())
                .build();
    }

    @Bean
    PasswordEncoder claves() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService usuarios(@Value("${app.usuario}") String usuario,
                                @Value("${app.contrasena}") String contrasena,
                                AccesoClienteService accesos, PasswordEncoder claves) {
        if (usuario.isBlank() || contrasena.isBlank()) {
            throw new IllegalArgumentException("Configure APP_USER y APP_PASSWORD antes de iniciar.");
        }
        String hash = claves.encode(contrasena);
        return nombre -> usuario.equals(nombre) ? User.withUsername(usuario).password(hash).roles("ADMIN").build()
                : accesos.buscarPorCorreo(nombre)
                        .orElseThrow(() -> new UsernameNotFoundException("Cuenta no encontrada."));
    }

    private static boolean esCliente(Object usuario) {
        return usuario instanceof AccesoClienteService.ClienteAutenticado;
    }
}
