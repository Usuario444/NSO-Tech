package com.ecommerce.service.respaldo;

import com.mongodb.ConnectionString;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.PropertySource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@PropertySource(value = "file:./.env.maintenance", ignoreResourceNotFound = true, encoding = "UTF-8")
public class RespaldoService {
    private static final Logger LOG = LoggerFactory.getLogger(RespaldoService.class);
    private final PostgresRespaldo postgres;
    private final MongoRespaldo mongo;
    private final BloqueoRespaldo bloqueo;
    private final String clave;
    private final String mongoOrigen;
    private final String mongoNube;
    private boolean mantenimientoConfirmado;
    private final Semaphore operacion = new Semaphore(1);

    RespaldoService(PostgresRespaldo postgres, MongoRespaldo mongo, BloqueoRespaldo bloqueo,
                    @Value("${BACKUP_SIGNING_KEY:}") String clave,
                    @Value("${spring.mongodb.uri}") String mongoOrigen,
                    @Value("${BACKUP_RESTORE_CLOUD_MONGO_URI:}") String mongoNube) {
        this.postgres = postgres;
        this.mongo = mongo;
        this.bloqueo = bloqueo;
        this.clave = clave;
        this.mongoOrigen = mongoOrigen;
        this.mongoNube = mongoNube;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void configurarMantenimiento(@Value("${BACKUP_MAINTENANCE_CONFIRMED:false}") boolean confirmado) {
        this.mantenimientoConfirmado = confirmado;
    }

    private void verificarMantenimiento() {
        if (!mantenimientoConfirmado) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Confirma la ventana sin escritores externos con BACKUP_MAINTENANCE_CONFIRMED antes de continuar.");
        }
    }

    public Disponibilidad disponibilidad() {
        boolean preparado = clave.length() >= 32 && postgres.enNube() && origenAtlasValido();
        return new Disponibilidad(preparado && postgres.exportacionConfigurada(),
                preparado && postgres.restauracionNubeConfigurada() && destinoAtlasValido());
    }

    public void exportar(DestinoArchivo destino) throws IOException {
        if (!disponibilidad().exportar()) throw noConfigurado();
        verificarMantenimiento();
        try (var trabajo = abrirTrabajo()) {
            Path archivo;
            try {
                capturar(trabajo.ruta);
                archivo = ArchivoRespaldo.empaquetar(trabajo.ruta, clave);
            } catch (ResponseStatusException error) {
                throw error;
            } catch (IOException | RuntimeException error) {
                throw fallo("No se pudo generar el respaldo.", error);
            }
            try (InputStream entrada = Files.newInputStream(archivo)) {
                entrada.transferTo(destino.abrir(Files.size(archivo)));
            }
        }
    }

    private void capturar(Path trabajo) throws IOException {
        var captura = bloqueo.capturaDeDatos();
        if (!captura.tryLock()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hay una escritura en curso. Intenta generar el respaldo de nuevo.");
        }
        try {
            postgres.exportar(trabajo.resolve(ArchivoRespaldo.POSTGRES));
            mongo.exportar(trabajo.resolve(ArchivoRespaldo.MONGO));
        } finally {
            captura.unlock();
        }
    }

    public Resultado restaurar(InputStream archivo) {
        if (!disponibilidad().restaurar()) throw noConfigurado();
        verificarMantenimiento();
        try (var trabajo = abrirTrabajo()) {
            try {
                ArchivoRespaldo.validar(archivo, trabajo.ruta, clave);
            } catch (IOException error) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Selecciona un ZIP completo generado y firmado por esta instalación.");
            }
            return recuperarNube(trabajo.ruta);
        } catch (IOException error) {
            throw fallo("No se pudo preparar la restauración.", error);
        }
    }

    private Resultado recuperarNube(Path trabajo) {
        var captura = bloqueo.capturaDeDatos();
        if (!captura.tryLock()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hay una escritura en curso. Intenta restaurar de nuevo cuando termine.");
        }
        try (var conexion = mongo.conectar(mongoNube)) {
            var destino = conexion.getDatabase(new ConnectionString(mongoNube).getDatabase());
            String huella = ArchivoRespaldo.huella(trabajo);
            var conteos = postgres.restauracionConfirmada(trabajo, huella);
            Long perfilesConfirmados = mongo.restauracionConfirmada(destino, trabajo.resolve(ArchivoRespaldo.MONGO), huella);
            var estado = postgres.estadoNube(trabajo);
            if ((conteos == null && estado == PostgresRespaldo.EstadoNube.OCUPADO)
                    || (perfilesConfirmados == null && mongo.tieneDocumentos(destino))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Supabase o Atlas contiene registros. La restauración requiere ambos destinos vacíos.");
            }
            if (perfilesConfirmados != null) {
                if (conteos == null) throw new IOException("Atlas está confirmado sin una confirmación de Supabase.");
                return new Resultado("Supabase y Atlas (restauración verificada)", conteos, perfilesConfirmados);
            }
            mongo.prepararIndice(destino);
            try (var sesion = conexion.startSession()) {
                sesion.startTransaction(com.mongodb.TransactionOptions.builder()
                        .readConcern(com.mongodb.ReadConcern.SNAPSHOT)
                        .writeConcern(com.mongodb.WriteConcern.MAJORITY).build());
                long perfiles = mongo.restaurarEnTransaccion(trabajo.resolve(ArchivoRespaldo.MONGO), destino, sesion);
                mongo.registrarRestauracion(destino, sesion, huella, perfiles);
                if (conteos == null) {
                    try {
                        conteos = postgres.restaurarNube(trabajo.resolve(ArchivoRespaldo.POSTGRES), estado, huella);
                    } catch (IOException error) {
                        conteos = postgres.restauracionConfirmada(trabajo, huella);
                        if (conteos == null) throw error;
                    }
                }
                try {
                    mongo.confirmar(sesion);
                } catch (RuntimeException error) {
                    Long verificados = mongo.restauracionConfirmada(destino, trabajo.resolve(ArchivoRespaldo.MONGO), huella);
                    if (verificados == null) {
                        throw fallo("Supabase está confirmado. Reintenta con el mismo respaldo para completar Atlas de forma segura.", error);
                    }
                    perfiles = verificados;
                }
                return new Resultado("Supabase (ecommerce) y Atlas (" + destino.getName() + ")", conteos, perfiles);
            }
        } catch (ResponseStatusException error) {
            throw error;
        } catch (IOException | RuntimeException error) {
            throw fallo("No se pudo completar la restauración en Supabase y Atlas.", error);
        } finally {
            captura.unlock();
        }
    }

    private boolean destinoAtlasValido() {
        try {
            if (!mongoNube.startsWith("mongodb+srv://")
                    || mongoNube.toLowerCase(java.util.Locale.ROOT).matches(".*[?&](tlsinsecure|tlsallowinvalidcertificates|tlsallowinvalidhostnames|timeoutms)=.*")) {
                return false;
            }
            var origen = new ConnectionString(mongoOrigen);
            var destino = new ConnectionString(mongoNube);
            return Boolean.TRUE.equals(destino.getSslEnabled())
                    && !Boolean.TRUE.equals(destino.getSslInvalidHostnameAllowed())
                    && "ecommerce_db".equals(destino.getDatabase())
                    && Objects.equals(origen.getDatabase(), destino.getDatabase())
                    && origen.getHosts().equals(destino.getHosts())
                    && destino.getCredential() != null && origen.getCredential() != null
                    && !Objects.equals(origen.getUsername(), destino.getUsername());
        } catch (IllegalArgumentException invalida) {
            return false;
        }
    }

    private boolean origenAtlasValido() {
        try {
            var origen = new ConnectionString(mongoOrigen);
            return origen.isSrvProtocol() && "ecommerce_db".equals(origen.getDatabase())
                    && origen.getHosts().stream().allMatch(host -> host.endsWith(".mongodb.net"))
                    && Boolean.TRUE.equals(origen.getSslEnabled())
                    && !Boolean.TRUE.equals(origen.getSslInvalidHostnameAllowed());
        } catch (IllegalArgumentException invalida) {
            return false;
        }
    }

    private Trabajo abrirTrabajo() throws IOException {
        if (!operacion.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya hay una operación de respaldo en curso.");
        }
        try {
            return new Trabajo(Files.createTempDirectory("nso-respaldo-"));
        } catch (IOException | RuntimeException error) {
            operacion.release();
            throw error;
        }
    }

    private static ResponseStatusException noConfigurado() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "La operación requiere configurar el entorno de respaldos.");
    }

    private static ResponseStatusException fallo(String detalle, Exception error) {
        LOG.warn("{} ({})", detalle, error.getClass().getSimpleName());
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, detalle);
    }

    private final class Trabajo implements AutoCloseable {
        private final Path ruta;

        Trabajo(Path ruta) {
            this.ruta = ruta;
        }

        @Override
        public void close() {
            try (var archivos = Files.newDirectoryStream(ruta)) {
                for (Path archivo : archivos) Files.deleteIfExists(archivo);
            } catch (IOException error) {
                LOG.warn("No se pudo limpiar el espacio temporal de respaldo.");
            } finally {
                try {
                    Files.deleteIfExists(ruta);
                } catch (IOException error) {
                    LOG.warn("No se pudo retirar el directorio temporal de respaldo.");
                }
                operacion.release();
            }
        }
    }

    @FunctionalInterface
    public interface DestinoArchivo {
        OutputStream abrir(long bytes) throws IOException;
    }

    public record Disponibilidad(boolean exportar, boolean restaurar) {}

    public record Resultado(String base, Map<String, Long> postgres, long perfilesMongo) {}
}
