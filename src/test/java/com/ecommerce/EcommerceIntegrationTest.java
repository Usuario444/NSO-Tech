package com.ecommerce;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.mongodb.core.MongoTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@EnabledIfEnvironmentVariable(named = "BD2_INTEGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ContextConfiguration(initializers = DestinoIntegracionAislado.class)
class EcommerceIntegrationTest {
    @LocalServerPort
    private int port;
    @Value("${app.usuario}")
    private String usuario;
    @Value("${app.contrasena}")
    private String contrasena;
    @Autowired
    private MongoTemplate mongo;
    @Autowired
    private JdbcTemplate sql;
    private final java.util.List<Integer> clientesCreados = new java.util.ArrayList<>();
    private final java.util.List<Integer> productosCreados = new java.util.ArrayList<>();
    private final String ejecucion = java.util.UUID.randomUUID().toString();
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    @Test
    void consultaComprasYGuardaPerfilEnMongo() throws Exception {
        iniciarSesion(http);
        var clientes = respuesta("GET", "/api/clientes?buscar=lucia.alvarez&limite=1", null, 200, false);
        assertThat(clientes.required("total").asInt()).isEqualTo(1);
        assertThat(clientes.required("elementos").get(0).required("idCliente").asInt()).isEqualTo(1);
        var pedidos = respuesta("GET", "/api/pedidos?idCliente=1&limite=1", null, 200, false);
        assertThat(pedidos.required("total").asInt()).isGreaterThanOrEqualTo(2);
        assertThat(pedidos.required("elementos").size()).isEqualTo(1);
        var ficha = respuesta("GET", "/api/integracion/1", null, 200, false);
        assertThat(ficha.required("pedidos").required("elementos").get(0).required("detalles").size()).isPositive();
        assertThat(ficha.required("totalHistoricoComprado").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("274.20"));

        var coleccion = mongo.getCollection("clientes_info");
        int idCliente = sql.queryForObject("INSERT INTO ecommerce.clientes (nombre,email,fecha_registro) VALUES (?,?,CURRENT_DATE) RETURNING id_cliente",
                Integer.class, "Fixture " + ejecucion, ejecucion + "@example.invalid");
        clientesCreados.add(idCliente);
        var filtro = new Document("id_cliente", idCliente);
        try {
            respuesta("PUT", "/api/clientes-info/" + idCliente + "/preferencias",
                    Map.of("idioma", "ES", "metodoPago", "Tarjeta", "notificaciones", false), 204, true);
            respuesta("POST", "/api/clientes-info/" + idCliente + "/comentarios", Map.of("texto", "Comentario de prueba."), 204, true);
            var perfil = respuesta("GET", "/api/integracion/" + idCliente, null, 200, false);
            assertThat(perfil.required("comentarios").get(0).required("texto").asString())
                    .isEqualTo("Comentario de prueba.");
            assertThat(perfil.required("preferencias").required("metodoPago").asString()).isEqualTo("Tarjeta");
            Document bson = coleccion.find(filtro).first();
            assertThat(bson).isNotNull();
            assertThat(bson.get("id_cliente")).isInstanceOf(Integer.class);
            Document comentario = bson.getList("comentarios", Document.class).getFirst();
            assertThat(comentario.keySet()).containsExactlyInAnyOrder("texto", "fecha");
            assertThat(comentario.get("fecha")).isInstanceOf(Date.class);
        } finally {
            coleccion.deleteOne(filtro);
        }
    }

    @Test
    void restringeEscriturasYCompruebaCsrf() throws Exception {
        assertThat(http.send(HttpRequest.newBuilder(uri("/api/clientes")).GET().build(),
                HttpResponse.BodyHandlers.discarding()).statusCode()).isIn(302, 401);
        iniciarSesion(http);
        respuesta("GET", "/api/integracion/2000000000", null, 404, false);
        respuesta("GET", "/api/clientes?limite=0", null, 400, false);
        respuesta("POST", "/api/clientes-info/2000000000/comentarios", Map.of("texto", "Texto"), 404, true);
        respuesta("POST", "/api/clientes-info/1/comentarios", Map.of("texto", " "), 400, true);
        respuesta("PUT", "/api/clientes-info/1/preferencias",
                Map.of("idioma", "ES", "metodoPago", "Tarjeta"), 400, true);
        respuesta("POST", "/api/clientes-info/1/comentarios", Map.of("texto", "Texto sin token"), 403, false);
        respuesta("POST", "/api/clientes", Map.of("nombre", "Cliente"), 403, true);
        respuesta("PUT", "/api/clientes/1", Map.of("nombre", "Cliente"), 403, true);
        respuesta("DELETE", "/api/clientes/1", null, 403, true);
        respuesta("POST", "/api/pedidos", Map.of("idCliente", 1), 403, true);
    }

    @Test
    void deshabilitaElPanelDeRespaldosConBasesLocales() throws Exception {
        iniciarSesion(http);
        var respaldo = respuesta("GET", "/api/respaldos", null, 200, false);
        assertThat(respaldo.required("exportar").asBoolean()).isFalse();
        assertThat(respaldo.required("restaurar").asBoolean()).isFalse();
        respuesta("POST", "/api/respaldos/exportar", null, 503, true);
    }

    @Test
    void registraYActualizaProductosConElRolDeAplicacion() throws Exception {
        iniciarSesion(http);
        int id = respuesta("POST", "/api/productos",
                Map.of("nombre", "Artículo " + ejecucion, "precio", "12.30"), 201, true)
                .required("idProducto").asInt();
        productosCreados.add(id);
        var actualizado = respuesta("PUT", "/api/productos/" + id,
                Map.of("nombre", "Artículo actualizado " + ejecucion, "precio", "14.30"), 200, true);
        assertThat(actualizado.required("precio").decimalValue()).isEqualByComparingTo("14.30");
    }

    @AfterEach
    void limpiarFixturesPropios() {
        try {
            for (Integer id : clientesCreados) {
                mongo.getCollection("clientes_info").deleteOne(new Document("id_cliente", id));
            }
        } finally {
            try {
                for (Integer id : clientesCreados) sql.update("DELETE FROM ecommerce.clientes WHERE id_cliente = ?", id);
            } finally {
                // También retira una creación cuya respuesta HTTP no hubiera llegado al cliente.
                sql.update("DELETE FROM ecommerce.productos WHERE nombre IN (?, ?)",
                        "Artículo " + ejecucion, "Artículo actualizado " + ejecucion);
                for (Integer id : productosCreados) sql.update("DELETE FROM ecommerce.productos WHERE id_producto = ?", id);
                sql.update("DELETE FROM ecommerce.clientes WHERE email = ?", ejecucion + "@example.invalid");
            }
        }
    }

    @Test
    void abreLaPortadaYRedirigeAlPanelDeAdministracion() throws Exception {
        var navegadorAdmin = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

        var portadaAdmin = navegadorAdmin.send(HttpRequest.newBuilder(uri("/")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(portadaAdmin.statusCode()).isEqualTo(200);
        assertThat(portadaAdmin.body()).contains("href=\"/login.html\"");
        var accesoAdmin = navegadorAdmin.send(HttpRequest.newBuilder(uri("/admin")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(accesoAdmin.statusCode()).isEqualTo(200);
        assertThat(accesoAdmin.body()).isEqualTo(portadaAdmin.body());
        assertThat(iniciarSesion(navegadorAdmin)).endsWith("/panel.html");
        for (String ruta : List.of("/cliente", "/portal/perfil.html", "/api/mi-perfil")) {
            assertThat(navegadorAdmin.send(HttpRequest.newBuilder(uri(ruta)).GET().build(),
                    HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
        }
        assertThat(navegadorAdmin.send(HttpRequest.newBuilder(uri("/panel.html")).GET().build(),
                HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
    }

    private String iniciarSesion(HttpClient navegador) throws Exception {
        var csrf = navegador.send(HttpRequest.newBuilder(uri("/api/csrf")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(csrf.statusCode()).isEqualTo(200);
        var token = json.readTree(csrf.body());
        String datos = "username=" + URLEncoder.encode(usuario, StandardCharsets.UTF_8)
                + "&password=" + URLEncoder.encode(contrasena, StandardCharsets.UTF_8)
                + "&" + token.required("parametro").asString() + "="
                + URLEncoder.encode(token.required("token").asString(), StandardCharsets.UTF_8);
        var inicio = navegador.send(HttpRequest.newBuilder(uri("/login"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(datos)).build(), HttpResponse.BodyHandlers.discarding());
        assertThat(inicio.statusCode()).isEqualTo(302);
        return inicio.headers().firstValue("Location").orElseThrow();
    }

    private URI uri(String ruta) {
        return URI.create("http://127.0.0.1:" + port + ruta);
    }

    private JsonNode respuesta(String metodo, String ruta, Object datos, int estado, boolean csrf) throws Exception {
        HttpRequest.Builder solicitud = HttpRequest.newBuilder(uri(ruta))
                .timeout(Duration.ofSeconds(10)).header("Accept", "application/json, application/problem+json");
        if (csrf) {
            JsonNode token = respuesta("GET", "/api/csrf", null, 200, false);
            solicitud.header(token.required("cabecera").asString(), token.required("token").asString());
        }
        if (datos == null) {
            solicitud.method(metodo, HttpRequest.BodyPublishers.noBody());
        } else {
            solicitud.header("Content-Type", "application/json").method(metodo,
                    HttpRequest.BodyPublishers.ofString(json.writeValueAsString(datos)));
        }
        HttpResponse<String> resultado = http.send(solicitud.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(resultado.statusCode()).as("%s %s", metodo, ruta).isEqualTo(estado);
        return resultado.body().isBlank() || resultado.headers().firstValue("Content-Type")
                .filter(tipo -> tipo.contains("json")).isEmpty() ? null : json.readTree(resultado.body());
    }
}
