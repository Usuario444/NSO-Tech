package com.ecommerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;

import com.ecommerce.repository.jpa.DetallePedidoRepository;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@EnabledIfEnvironmentVariable(named = "BD2_INTEGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EcommerceIntegrationTest {
    @LocalServerPort
    private int port;
    @Value("${app.usuario}")
    private String usuario;
    @Value("${app.contrasena}")
    private String contrasena;
    @Autowired
    private JdbcTemplate sql;
    @Autowired
    private MongoTemplate mongo;
    @MockitoSpyBean
    private DetallePedidoRepository detalle;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    @Test
    void integraPedidoHistoricoYPerfilConTiposNativos() throws Exception {
        int cliente = cliente();
        int producto = producto("12.30");
        assertThat(respuesta("GET", "/api/integracion/" + cliente, null, 200, false)
                .required("perfilMongoDisponible").asBoolean()).isFalse();

        var pedido = respuesta("POST", "/api/pedidos", Map.of("idCliente", cliente, "detalles",
                List.of(Map.of("idProducto", producto, "cantidad", 3))), 201, true);
        assertThat(pedido.required("total").decimalValue()).isEqualByComparingTo("36.90");
        respuesta("PUT", "/api/productos/" + producto,
                Map.of("nombre", "Precio actualizado", "precio", "99.00"), 200, true);
        String cuenta = habilitarCliente(cliente);
        var httpCliente = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        respuesta(httpCliente, cuenta, "POST", "/api/mi-perfil/comentarios",
                Map.of("texto", "Pedido completo."), 201, true);
        int idPedido = pedido.required("idPedido").asInt();
        respuesta(httpCliente, cuenta, "POST", "/api/mi-perfil/comentarios",
                Map.of("texto", "Llegó a tiempo.", "idPedido", idPedido), 201, true);
        respuesta(httpCliente, cuenta, "PUT", "/api/mi-perfil/preferencias",
                Map.of("idioma", "es", "metodoPago", "Tarjeta", "notificaciones", false), 200, true);

        var perfil = respuesta("GET", "/api/integracion/" + cliente, null, 200, false);
        assertThat(perfil.required("cliente").required("idCliente").asInt()).isEqualTo(cliente);
        assertThat(perfil.required("totalHistoricoComprado").decimalValue()).isEqualByComparingTo("36.90");
        assertThat(perfil.required("pedidos").get(0).required("detalles").get(0)
                .required("precioUnitario").decimalValue()).isEqualByComparingTo("12.30");
        assertThat(perfil.required("preferencias").required("idioma").asString()).isEqualTo("ES");
        assertThat(perfil.required("comentarios").get(0).required("texto").asString()).isEqualTo("Pedido completo.");
        assertThat(perfil.required("comentarios").get(1).required("idPedido").asInt()).isEqualTo(idPedido);

        Document bson = mongo.getCollection("clientes_info").find(new Document("id_cliente", cliente)).first();
        assertThat(bson).isNotNull();
        assertThat(bson.get("id_cliente")).isInstanceOf(Integer.class);
        assertThat(bson.getList("comentarios", Document.class).getFirst().get("fecha")).isInstanceOf(Date.class);
        assertThat(bson.getList("comentarios", Document.class).getFirst().get("id_pedido")).isNull();
        assertThat(bson.getList("comentarios", Document.class).get(1).getInteger("id_pedido")).isEqualTo(idPedido);
    }

    @Test
    void revierteLaCabeceraSiFallaLaEscrituraDeDetalle() throws Exception {
        int cliente = cliente();
        int producto = producto("31.40");
        doThrow(new DataIntegrityViolationException("Fallo de detalle controlado")).when(detalle).saveAll(anyList());

        respuesta("POST", "/api/pedidos", Map.of("idCliente", cliente, "detalles",
                List.of(Map.of("idProducto", producto, "cantidad", 1))), 409, true);
        assertThat(sql.queryForObject("SELECT count(*) FROM pedidos WHERE id_cliente = ?", Integer.class, cliente))
                .isZero();
    }

    @Test
    void respondeAValidacionAusenciaYProteccionCsrf() throws Exception {
        respuesta("GET", "/api/integracion/2000000000", null, 404, false);
        respuesta("POST", "/api/clientes-info/2000000000/comentarios",
                Map.of("texto", "Texto"), 403, true);
        respuesta("POST", "/api/clientes", Map.of("nombre", "", "email", "incorrecto"), 400, true);
        respuesta("POST", "/api/clientes", Map.of("nombre", "Operador", "email", "csrf@example.com"), 401, false);
        assertThat(sql.queryForObject("SELECT count(*) FROM clientes WHERE email = 'csrf@example.com'", Integer.class))
                .isZero();
    }

    @Test
    void separaLosRolesYUsaElClienteDeLaSesion() throws Exception {
        int cliente = cliente();
        int otroCliente = cliente();
        String cuenta = habilitarCliente(cliente);
        var httpCliente = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        int producto = producto("10.00");
        int pedidoPropio = registrarPedido(cliente, producto);
        int pedidoAjeno = registrarPedido(otroCliente, producto);

        respuesta("GET", "/api/mi-perfil", null, 403, false);
        respuesta("GET", "/api/mi-perfil/pedidos", null, 403, false);
        respuesta("POST", "/api/mi-perfil/comentarios", Map.of("texto", "Texto del administrador"), 403, true);
        respuesta(httpCliente, cuenta, "GET", "/panel.html", null, 403, false);
        for (String ruta : List.of("/api/clientes", "/api/productos", "/api/pedidos",
                "/api/clientes-info/" + otroCliente, "/api/integracion/" + otroCliente)) {
            respuesta(httpCliente, cuenta, "GET", ruta, null, 403, false);
        }
        respuesta(httpCliente, cuenta, "POST", "/api/clientes/" + otroCliente + "/acceso",
                Map.of("clave", "Otra-clave-de-prueba"), 403, true);
        var compras = respuesta(httpCliente, cuenta, "GET", "/api/mi-perfil/pedidos?idCliente=" + otroCliente,
                null, 200, false);
        assertThat(compras.size()).isEqualTo(1);
        assertThat(compras.get(0).required("idPedido").asInt()).isEqualTo(pedidoPropio);
        respuesta(httpCliente, cuenta, "POST", "/api/mi-perfil/comentarios",
                Map.of("texto", "No pertenece a este cliente.", "idPedido", pedidoAjeno), 404, true);
        respuesta(httpCliente, cuenta, "POST", "/api/mi-perfil/comentarios?idCliente=" + otroCliente,
                Map.of("texto", "Comentario del titular."), 201, true);

        var propio = respuesta(httpCliente, cuenta, "GET", "/api/mi-perfil?idCliente=" + otroCliente, null, 200, false);
        assertThat(propio.required("idCliente").asInt()).isEqualTo(cliente);
        assertThat(propio.required("comentarios").size()).isEqualTo(1);
        assertThat(respuesta("GET", "/api/clientes-info/" + otroCliente, null, 200, false)
                .required("comentarios").size()).isZero();
    }

    @Test
    void abreLaPortadaYRedirigeCadaSesionASuPanel() throws Exception {
        int cliente = cliente();
        String cuenta = habilitarCliente(cliente);
        var navegadorCliente = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        var navegadorAdmin = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

        var portadaAdmin = navegadorAdmin.send(HttpRequest.newBuilder(uri("/")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(portadaAdmin.statusCode()).isEqualTo(200);
        assertThat(portadaAdmin.body()).contains("href=\"/login.html\"");
        var accesoAdmin = navegadorAdmin.send(HttpRequest.newBuilder(uri("/admin")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(accesoAdmin.statusCode()).isEqualTo(200);
        assertThat(accesoAdmin.body()).isEqualTo(portadaAdmin.body());
        var portada = navegadorCliente.send(HttpRequest.newBuilder(uri("/cliente")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(portada.statusCode()).isEqualTo(200);
        assertThat(portada.body()).contains("/portal/ingresar.html").doesNotContain("Pedidos recientes");
        assertThat(iniciarSesion(navegadorCliente, cuenta, true)).endsWith("/portal/perfil.html");
        assertThat(iniciarSesion(navegadorAdmin, usuario + ":" + contrasena, false)).endsWith("/panel.html");

        assertThat(navegadorCliente.send(HttpRequest.newBuilder(uri("/portal/perfil.html")).GET().build(),
                HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
        assertThat(navegadorCliente.send(HttpRequest.newBuilder(uri("/panel.html")).GET().build(),
                HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
        assertThat(navegadorAdmin.send(HttpRequest.newBuilder(uri("/panel.html")).GET().build(),
                HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
        respuesta("DELETE", "/api/clientes/" + cliente, null, 204, true);
        assertThat(navegadorCliente.send(HttpRequest.newBuilder(uri("/api/mi-perfil"))
                        .header("Accept", "application/json").GET().build(),
                HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(404);
    }

    private String iniciarSesion(HttpClient navegador, String credenciales, boolean cliente) throws Exception {
        var csrf = navegador.send(HttpRequest.newBuilder(uri("/api/csrf")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(csrf.statusCode()).isEqualTo(200);
        var token = json.readTree(csrf.body());
        String[] partes = credenciales.split(":", 2);
        String datos = "username=" + URLEncoder.encode(partes[0], StandardCharsets.UTF_8)
                + "&password=" + URLEncoder.encode(partes[1], StandardCharsets.UTF_8)
                + "&" + token.required("parametro").asString() + "="
                + URLEncoder.encode(token.required("token").asString(), StandardCharsets.UTF_8)
                + (cliente ? "&portal=cliente" : "");
        var inicio = navegador.send(HttpRequest.newBuilder(uri("/login"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(datos)).build(), HttpResponse.BodyHandlers.discarding());
        assertThat(inicio.statusCode()).isEqualTo(302);
        return inicio.headers().firstValue("Location").orElseThrow();
    }

    private URI uri(String ruta) {
        return URI.create("http://127.0.0.1:" + port + ruta);
    }

    private String habilitarCliente(int id) throws Exception {
        String correo = respuesta("GET", "/api/clientes/" + id, null, 200, false).required("email").asString();
        String clave = "Cuenta-demo-" + UUID.randomUUID();
        respuesta("POST", "/api/clientes/" + id + "/acceso", Map.of("clave", clave), 204, true);
        return correo + ":" + clave;
    }

    private int cliente() throws Exception {
        return respuesta("POST", "/api/clientes",
                Map.of("nombre", "Cliente de integración", "email", UUID.randomUUID() + "@example.com"),
                201, true).required("idCliente").asInt();
    }

    private int producto(String precio) throws Exception {
        return respuesta("POST", "/api/productos", Map.of("nombre", "Artículo de integración", "precio", precio),
                201, true).required("idProducto").asInt();
    }

    private int registrarPedido(int cliente, int producto) throws Exception {
        return respuesta("POST", "/api/pedidos", Map.of("idCliente", cliente, "detalles",
                List.of(Map.of("idProducto", producto, "cantidad", 1))), 201, true).required("idPedido").asInt();
    }

    private JsonNode respuesta(String metodo, String ruta, Object datos, int estado, boolean csrf) throws Exception {
        return respuesta(http, usuario + ":" + contrasena, metodo, ruta, datos, estado, csrf);
    }

    private JsonNode respuesta(HttpClient clienteHttp, String credenciales, String metodo, String ruta, Object datos,
                               int estado, boolean csrf) throws Exception {
        HttpRequest.Builder solicitud = HttpRequest.newBuilder(uri(ruta))
                .timeout(Duration.ofSeconds(10)).header("Accept", "application/json, application/problem+json")
                .header("Authorization", "Basic " + Base64.getEncoder()
                        .encodeToString(credenciales.getBytes(StandardCharsets.UTF_8)));
        if (csrf) {
            JsonNode token = respuesta(clienteHttp, credenciales, "GET", "/api/csrf", null, 200, false);
            solicitud.header(token.required("cabecera").asString(), token.required("token").asString());
        }
        if (datos == null) {
            solicitud.method(metodo, HttpRequest.BodyPublishers.noBody());
        } else {
            solicitud.header("Content-Type", "application/json").method(metodo,
                    HttpRequest.BodyPublishers.ofString(json.writeValueAsString(datos)));
        }
        HttpResponse<String> resultado = clienteHttp.send(solicitud.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(resultado.statusCode()).as("%s %s", metodo, ruta).isEqualTo(estado);
        return resultado.body().isBlank() || resultado.headers().firstValue("Content-Type")
                .filter(tipo -> tipo.contains("json")).isEmpty() ? null : json.readTree(resultado.body());
    }
}
