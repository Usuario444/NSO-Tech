package com.ecommerce.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.ecommerce.controller.*;
import com.ecommerce.model.dto.*;
import com.ecommerce.service.*;
import com.ecommerce.service.respaldo.BloqueoRespaldo;
import com.ecommerce.service.respaldo.RespaldoService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.Lock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.json.JsonMapper;

class HttpContratoTest {
    private AnnotationConfigWebApplicationContext contexto;
    private MockMvc http;
    private ProductoService productos;
    private PedidoService pedidos;
    private ClienteInfoService perfiles;
    private Lock escritura;
    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void preparar() {
        contexto = new AnnotationConfigWebApplicationContext();
        contexto.setServletContext(new MockServletContext());
        contexto.getEnvironment().getPropertySources().addFirst(new MapPropertySource("prueba",
                Map.of("app.usuario", "admin", "app.contrasena", "clave-solo-pruebas")));
        contexto.register(Config.class);
        contexto.refresh();
        http = MockMvcBuilders.webAppContextSetup(contexto)
                .addFilters(contexto.getBean(FilterChainProxy.class)).build();
        productos = contexto.getBean(ProductoService.class);
        pedidos = contexto.getBean(PedidoService.class);
        perfiles = contexto.getBean(ClienteInfoService.class);
        escritura = mock(Lock.class);
        when(escritura.tryLock()).thenReturn(true);
        when(contexto.getBean(BloqueoRespaldo.class).escrituraDeNegocio()).thenReturn(escritura);
        clearInvocations(contexto.getBean(RespaldoService.class));
    }

    @AfterEach
    void cerrar() {
        contexto.close();
    }

    private MockHttpSession sesion(String rol) {
        var sesion = new MockHttpSession();
        sesion.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated("prueba", null,
                        AuthorityUtils.createAuthorityList("ROLE_" + rol))));
        return sesion;
    }

    private MockHttpServletRequestBuilder conCsrf(MockHttpServletRequestBuilder solicitud, MockHttpSession sesion)
            throws Exception {
        var respuesta = http.perform(get("/api/csrf").session(sesion)).andReturn().getResponse();
        var token = json.readTree(respuesta.getContentAsString());
        return solicitud.session(sesion).header(token.required("cabecera").asString(), token.required("token").asString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/productos", "/api/productos/conteo", "/api/pedidos/actividad",
            "/api/integracion/1/pedidos", "/api/clientes-info/1/comentarios", "/api/clientes-info/1/resumen"})
    void exigeAdministradorParaLecturas(String ruta) throws Exception {
        http.perform(get(ruta)).andExpect(status().is3xxRedirection());
        http.perform(get(ruta).session(sesion("USER"))).andExpect(status().isForbidden());
        verifyNoInteractions(productos, pedidos, perfiles);
    }

    @Test
    void crearYActualizarConservanContratoYValidacion() throws Exception {
        var producto = new ProductoDTO(17, "Monitor", new BigDecimal("50.00"));
        when(productos.crear(any())).thenReturn(producto);
        when(productos.actualizar(eq(17), any())).thenReturn(producto);
        var sesion = sesion("ADMIN");
        http.perform(conCsrf(post("/api/productos").contentType("application/json")
                .content("{\"nombre\":\"Monitor\",\"precio\":50}"), sesion))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.idProducto").value(17));
        http.perform(conCsrf(put("/api/productos/17").contentType("application/json")
                .content("{\"nombre\":\"Monitor\",\"precio\":50}"), sesion))
                .andExpect(status().isOk()).andExpect(jsonPath("$.precio").value(50));
        verify(productos).actualizar(17, new ProductoDTO.Solicitud("Monitor", new BigDecimal("50")));
        verify(escritura, times(2)).unlock();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"nombre\":\" \",\"precio\":1}", "{\"nombre\":\"A\",\"precio\":-1}", "{", "{}"})
    void rechazaProductosInvalidosCon400SinEscribir(String cuerpo) throws Exception {
        http.perform(conCsrf(post("/api/productos").contentType("application/json").content(cuerpo), sesion("ADMIN")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(productos);
    }

    @Test
    void csrfYRolProtegenEscrituras() throws Exception {
        http.perform(post("/api/productos").session(sesion("ADMIN")).contentType("application/json")
                .content("{\"nombre\":\"A\",\"precio\":1}")).andExpect(status().isForbidden());
        http.perform(conCsrf(post("/api/productos").contentType("application/json")
                .content("{\"nombre\":\"A\",\"precio\":1}"), sesion("USER"))).andExpect(status().isForbidden());
        verifyNoInteractions(productos);
    }

    @Test
    void mantenimientoDevuelveCodigoEstableSinEjecutarServicio() throws Exception {
        when(escritura.tryLock()).thenReturn(false);
        http.perform(conCsrf(post("/api/productos").contentType("application/json")
                .content("{\"nombre\":\"A\",\"precio\":1}"), sesion("ADMIN")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.codigo").value("RESPALDO_EN_CURSO"));
        verifyNoInteractions(productos);
        verify(escritura, never()).unlock();
    }

    @Test
    void conflictoDeIntegridadConserva409SinCodigoDeMantenimiento() throws Exception {
        when(productos.crear(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("fixture"));
        http.perform(conCsrf(post("/api/productos").contentType("application/json")
                .content("{\"nombre\":\"A\",\"precio\":1}"), sesion("ADMIN")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").doesNotExist());
        verify(escritura).unlock();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/pedidos?limite=0", "/api/pedidos?pagina=-1", "/api/pedidos?idCliente=0",
            "/api/clientes-info/1/comentarios?limite=51", "/api/integracion/1/pedidos?pagina=1000001"})
    void validaLimitesDePaginacion(String ruta) throws Exception {
        http.perform(get(ruta).session(sesion("ADMIN"))).andExpect(status().isBadRequest());
        verifyNoInteractions(pedidos, perfiles);
    }

    @Test
    void mantiene404DeClienteInexistenteYDetallePublicoDelPedido() throws Exception {
        when(pedidos.listar(999, 0, 20)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
        http.perform(get("/api/pedidos?idCliente=999").session(sesion("ADMIN"))).andExpect(status().isNotFound());
        var detalle = new PedidoConDetalleDTO.Detalle(11, 7, "Monitor", 2, BigDecimal.TEN, new BigDecimal("20"));
        when(pedidos.listar(null, 0, 20)).thenReturn(new PaginaDTO<>(List.of(new PedidoConDetalleDTO(
                1, 2, LocalDate.of(2026, 1, 1), new BigDecimal("20"), List.of(detalle))), 0, 1, 1));
        http.perform(get("/api/pedidos").session(sesion("ADMIN")))
                .andExpect(jsonPath("$.elementos[0].detalles[0].idDetalle").value(11))
                .andExpect(jsonPath("$.elementos[0].detalles[0].idProducto").value(7));
    }

    @Test
    void rutasLigerasSonAccesiblesAlAdministrador() throws Exception {
        when(productos.contar()).thenReturn(45000L);
        when(productos.listar()).thenReturn(List.of());
        when(pedidos.actividadReciente()).thenReturn(new PaginaDTO<>(List.of(), 0, 0, 0));
        http.perform(get("/api/productos/conteo").session(sesion("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string("45000"));
        http.perform(get("/api/productos").session(sesion("ADMIN"))).andExpect(status().isOk());
        http.perform(get("/api/pedidos/actividad").session(sesion("ADMIN"))).andExpect(status().isOk());
    }

    @Test
    void respaldosExigenAdministradorYCsrf() throws Exception {
        var respaldos = contexto.getBean(RespaldoService.class);
        http.perform(get("/api/respaldos")).andExpect(status().is3xxRedirection());
        http.perform(get("/api/respaldos").session(sesion("USER"))).andExpect(status().isForbidden());
        http.perform(post("/api/respaldos/exportar").session(sesion("ADMIN"))).andExpect(status().isForbidden());
        http.perform(conCsrf(post("/api/respaldos/exportar"), sesion("USER"))).andExpect(status().isForbidden());
        verifyNoInteractions(respaldos);
        http.perform(conCsrf(post("/api/respaldos/exportar"), sesion("ADMIN"))).andExpect(status().isOk());
        verify(respaldos).exportar(any());
        verifyNoInteractions(escritura);
    }

    @Test
    void validaComentarioYPreferenciasAntesDeEscribir() throws Exception {
        http.perform(conCsrf(post("/api/clientes-info/1/comentarios").contentType("application/json")
                .content("{\"texto\":\"  \"}"), sesion("ADMIN"))).andExpect(status().isBadRequest());
        http.perform(conCsrf(put("/api/clientes-info/1/preferencias").contentType("application/json")
                .content("{\"idioma\":\"ES\",\"metodoPago\":\"Tarjeta\"}"), sesion("ADMIN")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(perfiles);
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({Seguridad.class, ProductoController.class, PedidoController.class, ClienteInfoController.class,
            IntegracionController.class, SesionController.class, RespaldoController.class, ErroresApi.class})
    static class Config {
        @Bean ProductoService productos() { return mock(ProductoService.class); }
        @Bean PedidoService pedidos() { return mock(PedidoService.class); }
        @Bean ClienteInfoService perfiles() { return mock(ClienteInfoService.class); }
        @Bean IntegracionService integracion() { return mock(IntegracionService.class); }
        @Bean BloqueoRespaldo bloqueo() { return mock(BloqueoRespaldo.class); }
        @Bean RespaldoService respaldos() { return mock(RespaldoService.class); }
    }
}
