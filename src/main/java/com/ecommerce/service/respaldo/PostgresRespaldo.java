package com.ecommerce.service.respaldo;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class PostgresRespaldo {
    private static final Logger LOG = LoggerFactory.getLogger(PostgresRespaldo.class);
    private final String origen;
    private final String usuario;
    private final String clave;
    private final String directorioBin;
    private final String usuarioRestauracionNube;
    private final String claveRestauracionNube;
    private static final List<String> TABLAS = List.of("clientes", "productos", "pedidos", "detalle_pedido");
    private static final String CONTEOS = """
            SELECT (SELECT count(*) FROM ecommerce.clientes),
                   (SELECT count(*) FROM ecommerce.productos),
                   (SELECT count(*) FROM ecommerce.pedidos),
                   (SELECT count(*) FROM ecommerce.detalle_pedido)
            """;
    private static final String HUELLA_DATOS = "SELECT " + java.util.stream.IntStream.range(0, 4)
            .mapToObj(i -> "(SELECT md5(coalesce(string_agg(md5(row_to_json(t)::text), '' ORDER BY "
                    + List.of("id_cliente", "id_producto", "id_pedido", "id_detalle").get(i)
                    + "), '')) FROM ecommerce." + TABLAS.get(i) + " t)")
            .collect(Collectors.joining(" || ':' || "));
    static final String PERMISOS = """
            GRANT USAGE ON SCHEMA ecommerce TO ecommerce_app;
            GRANT USAGE ON SCHEMA ecommerce TO ecommerce_backup;
            REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA ecommerce FROM ecommerce_app;
            REVOKE ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA ecommerce FROM ecommerce_app;
            GRANT SELECT ON ecommerce.clientes, ecommerce.pedidos, ecommerce.detalle_pedido TO ecommerce_app;
            GRANT SELECT, INSERT, UPDATE ON ecommerce.productos TO ecommerce_app;
            GRANT SELECT ON ecommerce.clientes, ecommerce.productos, ecommerce.pedidos, ecommerce.detalle_pedido
                TO ecommerce_backup;
            SELECT format('GRANT USAGE ON SEQUENCE %s TO ecommerce_app',
                          pg_get_serial_sequence('ecommerce.productos','id_producto'))
            \\gexec
            SELECT format('GRANT SELECT ON SEQUENCE %s TO ecommerce_backup', pg_get_serial_sequence(tabla,columna))
            FROM (VALUES ('ecommerce.clientes','id_cliente'), ('ecommerce.productos','id_producto'),
                         ('ecommerce.pedidos','id_pedido'), ('ecommerce.detalle_pedido','id_detalle')) AS ids(tabla,columna)
            \\gexec
            """;

    Map<String, Long> restauracionConfirmada(Path trabajo, String huella) throws IOException {
        validarHuella(huella);
        if (!"t".equals(consultaNube(trabajo,
                "SELECT to_regclass('nso_respaldo.restauracion') IS NOT NULL"))) return null;
        String marca = consultaNube(trabajo, "SELECT huella FROM nso_respaldo.restauracion WHERE id = 1");
        if (marca.isBlank()) return null;
        if (!huella.equals(marca)) throw new IOException("El destino corresponde a otro respaldo.");
        String firma = consultaNube(trabajo, "SELECT firma FROM nso_respaldo.restauracion WHERE id = 1");
        if (!firma.equals(consultaNube(trabajo, HUELLA_DATOS))) {
            throw new IOException("Los datos de Supabase cambiaron después de la restauración.");
        }
        return leerConteos(consultaNube(trabajo, CONTEOS));
    }

    private static void validarHuella(String huella) {
        if (!huella.matches("[a-f0-9]{64}")) throw new IllegalArgumentException("Huella de respaldo inválida.");
    }

    PostgresRespaldo(@Value("${spring.datasource.url}") String origen,
                    @Value("${BACKUP_SOURCE_CLOUD_USER:}") String usuarioNube,
                    @Value("${BACKUP_SOURCE_CLOUD_PASSWORD:}") String claveNube,
                    @Value("${BACKUP_PG_BIN:}") String directorioBin,
                    @Value("${BACKUP_RESTORE_CLOUD_PG_USER:}") String usuarioRestauracionNube,
                    @Value("${BACKUP_RESTORE_CLOUD_PG_PASSWORD:}") String claveRestauracionNube) {
        this.origen = origen;
        this.usuario = usuarioNube;
        this.clave = claveNube;
        this.directorioBin = directorioBin;
        this.usuarioRestauracionNube = usuarioRestauracionNube;
        this.claveRestauracionNube = claveRestauracionNube;
    }

    boolean exportacionConfigurada() {
        return !usuario.isBlank() && !clave.isBlank();
    }

    boolean enNube() {
        try {
            String host = URI.create(origen.replaceFirst("^jdbc:", "")).getHost();
            return host != null && (host.endsWith(".supabase.com") || host.endsWith(".supabase.co"));
        } catch (IllegalArgumentException invalida) {
            return false;
        }
    }

    boolean restauracionNubeConfigurada() {
        return !usuarioRestauracionNube.isBlank() && !claveRestauracionNube.isBlank();
    }

    enum EstadoNube {
        SIN_ESQUEMA, VACIO, OCUPADO
    }

    EstadoNube estadoNube(Path trabajo) throws IOException {
        String resultado = consultaNube(trabajo, """
                SELECT CASE
                    WHEN to_regnamespace('ecommerce') IS NULL THEN 'SIN_ESQUEMA'
                    WHEN (SELECT count(*) FROM pg_tables WHERE schemaname = 'ecommerce') = 4
                         AND to_regclass('ecommerce.clientes') IS NOT NULL
                         AND to_regclass('ecommerce.productos') IS NOT NULL
                         AND to_regclass('ecommerce.pedidos') IS NOT NULL
                         AND to_regclass('ecommerce.detalle_pedido') IS NOT NULL THEN 'VACIO'
                    ELSE 'OCUPADO'
                END
                """);
        EstadoNube estado = EstadoNube.valueOf(resultado);
        if (estado == EstadoNube.VACIO && leerConteos(consultaNube(trabajo, CONTEOS))
                .values().stream().anyMatch(total -> total != 0L)) {
            return EstadoNube.OCUPADO;
        }
        return estado;
    }

    Map<String, Long> restaurarNube(Path archivo, EstadoNube estado, String huella) throws IOException {
        validarHuella(huella);
        Path trabajo = archivo.getParent();
        Path inicio = trabajo.resolve("control.sql");
        Path salida = trabajo.resolve("nube.sql");
        if (estado == EstadoNube.SIN_ESQUEMA) {
            Files.writeString(inicio, """
                    DO $$ BEGIN
                        IF to_regnamespace('ecommerce') IS NOT NULL THEN
                            RAISE EXCEPTION 'El esquema cambió durante la restauración';
                        END IF;
                    END $$;
                    """);
            Path esquema = trabajo.resolve("esquema.sql");
            prepararEsquema(archivo, esquema, usuarioRestauracionNube, claveRestauracionNube);
            pgRestoreNube(archivo, "--section=data", "--section=post-data", "--file=" + salida, archivo.toString());
        } else if (estado == EstadoNube.VACIO) {
            Files.writeString(inicio, """
                    LOCK TABLE ecommerce.clientes, ecommerce.productos, ecommerce.pedidos,
                               ecommerce.detalle_pedido IN ACCESS EXCLUSIVE MODE;
                    DO $$ BEGIN
                        IF EXISTS (SELECT FROM ecommerce.clientes)
                            OR EXISTS (SELECT FROM ecommerce.productos)
                            OR EXISTS (SELECT FROM ecommerce.pedidos)
                            OR EXISTS (SELECT FROM ecommerce.detalle_pedido) THEN
                            RAISE EXCEPTION 'El destino contiene registros';
                        END IF;
                    END $$;
                    """);
            Path orden = trabajo.resolve("orden.list");
            listaDatos(archivo, orden);
            pgRestoreNube(archivo, "--data-only", "--use-list=" + orden, "--file=" + salida, archivo.toString());
        } else {
            throw new IOException("El destino de Supabase ya contiene registros.");
        }
        Path permisos = trabajo.resolve("permisos.sql");
        Files.writeString(permisos, PERMISOS + """
                CREATE SCHEMA IF NOT EXISTS nso_respaldo;
                REVOKE ALL ON SCHEMA nso_respaldo FROM PUBLIC;
                CREATE TABLE IF NOT EXISTS nso_respaldo.restauracion (
                    id integer PRIMARY KEY CHECK (id = 1), huella text NOT NULL, firma text NOT NULL);
                REVOKE ALL ON nso_respaldo.restauracion FROM PUBLIC;
                INSERT INTO nso_respaldo.restauracion (id, huella, firma)
                """ + "SELECT 1, '" + huella + "', firma FROM (" + HUELLA_DATOS + ") AS datos(firma);\n"
                + CONTEOS + ";");
        var args = new ArrayList<>(List.of("-X", "-qAt", "--dbname=" + urlLibpq(),
                "--single-transaction", "-v", "ON_ERROR_STOP=1", "--file=" + inicio));
        if (estado == EstadoNube.SIN_ESQUEMA) {
            args.add("--file=" + trabajo.resolve("esquema.sql"));
        }
        args.addAll(List.of("--file=" + salida, "--file=" + permisos));
        String conteos = ejecutar("psql", usuarioRestauracionNube, claveRestauracionNube, trabajo,
                args.toArray(String[]::new));
        return leerConteos(conteos.lines().reduce((anterior, ultima) -> ultima).orElse(""));
    }

    String consultaNube(Path trabajo, String sql) throws IOException {
        return ejecutar("psql", usuarioRestauracionNube, claveRestauracionNube, trabajo, "-X", "-qAt",
                "--dbname=" + urlLibpq(), "-v", "ON_ERROR_STOP=1", "-c", sql);
    }

    private void pgRestoreNube(Path archivo, String... opciones) throws IOException {
        var args = new ArrayList<>(List.of("--no-owner", "--no-privileges"));
        args.addAll(List.of(opciones));
        ejecutar("pg_restore", usuarioRestauracionNube, claveRestauracionNube, archivo.getParent(),
                args.toArray(String[]::new));
    }

    private void listaDatos(Path archivo, Path orden) throws IOException {
        String toc = ejecutar("pg_restore", usuarioRestauracionNube, claveRestauracionNube, archivo.getParent(),
                "--list", archivo.toString());
        Files.write(orden, ordenarDatos(toc));
    }

    static List<String> ordenarDatos(String toc) throws IOException {
        List<String> lineas = toc.lines().toList();
        var entradas = new ArrayList<String>();
        for (String tabla : TABLAS) {
            var filas = lineas.stream().filter(linea -> linea.contains(" TABLE DATA ecommerce " + tabla + " "))
                    .toList();
            if (filas.size() != 1) throw new IOException("El respaldo no contiene las cuatro tablas esperadas.");
            entradas.add(filas.getFirst());
        }
        entradas.addAll(lineas.stream().filter(linea -> linea.contains(" SEQUENCE SET ecommerce ")).toList());
        return entradas;
    }

    void exportar(Path archivo) throws IOException {
        ejecutar("pg_dump", usuario, clave, archivo.getParent(), "--dbname=" + urlLibpq(),
                "--format=custom", "--schema=ecommerce", "--no-owner", "--no-privileges", "--file=" + archivo);
    }

    private void prepararEsquema(Path archivo, Path esquema, String cuenta, String password) throws IOException {
        ejecutar("pg_restore", cuenta, password, archivo.getParent(), "--section=pre-data",
                "--no-owner", "--no-privileges", "--file=" + esquema, archivo.toString());
        // Supabase agrega pg_attver a la metadata de columnas; PostgreSQL estándar no admite esa opción.
        var estructura = Files.readAllLines(esquema).stream()
                .filter(linea -> !linea.matches("ALTER TABLE ONLY ecommerce[.].+ ALTER COLUMN .+ SET [(]pg_attver=[0-9]+[)];"))
                .toList();
        Files.write(esquema, estructura);
    }

    private static Map<String, Long> leerConteos(String conteos) throws IOException {
        String[] filas = conteos.split("[|]");
        if (filas.length != 4) throw new IOException("No se pudieron leer los conteos de PostgreSQL.");
        return Map.of("clientes", Long.parseLong(filas[0]), "productos", Long.parseLong(filas[1]),
                "pedidos", Long.parseLong(filas[2]), "detalle_pedido", Long.parseLong(filas[3]));
    }

    private String urlLibpq() throws IOException {
        try {
            URI uri = URI.create(origen.replaceFirst("^jdbc:", ""));
            if (!"postgresql".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getPath() == null || uri.getPath().startsWith("/ecommerce_restore_")) {
                throw new IOException("La URL de origen PostgreSQL es incompatible con el respaldo.");
            }
            String query = uri.getRawQuery() == null ? "" : Arrays.stream(uri.getRawQuery().split("&"))
                    .filter(parte -> parte.startsWith("sslmode=") || parte.startsWith("sslrootcert="))
                    .collect(Collectors.joining("&"));
            if (!query.matches("(^|.*&)sslmode=verify-full(&.*|$)")) {
                throw new IOException("El respaldo remoto requiere validar TLS de PostgreSQL.");
            }
            return "postgresql://" + uri.getRawAuthority() + uri.getRawPath()
                    + "?" + (query.isEmpty() ? "" : query + "&") + "connect_timeout=5";
        } catch (IllegalArgumentException error) {
            throw new IOException("La URL de origen PostgreSQL no es válida.", error);
        }
    }

    String ejecutar(String herramienta, String cuenta, String password, Path trabajo, String... args)
            throws IOException {
        String comando = directorioBin.isBlank() ? herramienta
                : Path.of(directorioBin, herramienta + (System.getProperty("os.name").startsWith("Windows")
                        ? ".exe" : "")).toString();
        List<String> argumentos = new ArrayList<>();
        argumentos.add(comando);
        argumentos.add("-w");
        argumentos.addAll(List.of(args));
        Path salida = trabajo.resolve("postgres.log");
        ProcessBuilder proceso = new ProcessBuilder(argumentos).redirectErrorStream(true).redirectOutput(salida.toFile());
        Map<String, String> entorno = proceso.environment();
        entorno.keySet().removeIf(variable -> variable.startsWith("PG"));
        entorno.put("PGUSER", cuenta);
        entorno.put("PGPASSWORD", password);
        Process ejecutando = proceso.start();
        try {
            if (!ejecutando.waitFor(120, TimeUnit.SECONDS)) {
                throw new IOException(herramienta + " excedió el tiempo disponible.");
            }
            if (ejecutando.exitValue() != 0) {
                LOG.warn("{} terminó con código {}", herramienta, ejecutando.exitValue());
                throw new IOException(herramienta + " no pudo completar la operación.");
            }
            return Files.readString(salida).strip();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Operación de PostgreSQL interrumpida.", error);
        } finally {
            if (ejecutando.isAlive()) ejecutando.destroyForcibly();
        }
    }
}
