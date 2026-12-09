package com.ecommerce.service.respaldo;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class BloqueoRespaldo {
    private final ReentrantReadWriteLock bloqueo = new ReentrantReadWriteLock(true);
    private final DataSource datos;

    BloqueoRespaldo() {
        this.datos = null;
    }

    BloqueoRespaldo(DataSource datos) {
        this.datos = datos;
    }

    @Autowired
    public BloqueoRespaldo(@Value("${spring.datasource.url}") String url,
                           @Value("${spring.datasource.username}") String usuario,
                           @Value("${spring.datasource.password}") String clave) {
        if (url.matches(".*:6543/.*")) {
            throw new IllegalArgumentException("La coordinación requiere conexión directa o session pooler.");
        }
        // Las conexiones que sostienen los bloqueos no consumen el pool de consultas de negocio.
        var pool = new HikariDataSource();
        pool.setJdbcUrl(url);
        pool.setUsername(usuario);
        pool.setPassword(clave);
        pool.setPoolName("coordinacion-respaldo");
        pool.setMaximumPoolSize(2);
        pool.setMinimumIdle(0);
        pool.setConnectionTimeout(5000);
        this.datos = pool;
    }

    @PreDestroy
    void cerrarPool() {
        if (datos instanceof HikariDataSource pool) pool.close();
    }

    public Lock escrituraDeNegocio() {
        return new Coordinado(bloqueo.readLock(), true);
    }

    Lock capturaDeDatos() {
        return new Coordinado(bloqueo.writeLock(), false);
    }

    private final class Coordinado implements Lock {
        private final Lock local;
        private final String sufijo;
        private final ThreadLocal<Permiso> permiso = new ThreadLocal<>();

        Coordinado(Lock local, boolean compartido) {
            this.local = local;
            this.sufijo = compartido ? "_shared" : "";
        }

        private boolean adquirir(boolean esperar) {
            Permiso actual = permiso.get();
            if (actual != null) {
                actual.profundidad++;
                return true;
            }
            Connection conexion = null;
            try {
                if (datos == null) {
                    permiso.set(new Permiso(null));
                    return true;
                }
                conexion = datos.getConnection();
                try (var consulta = conexion.createStatement()) {
                    consulta.setQueryTimeout(120);
                    try (var resultado = consulta.executeQuery("SELECT pg_" + (esperar ? "" : "try_")
                            + "advisory_lock" + sufijo + "(721904315)")) {
                        resultado.next();
                        if (esperar || resultado.getBoolean(1)) {
                            permiso.set(new Permiso(conexion));
                            return true;
                        }
                    }
                }
                conexion.close();
                return false;
            } catch (SQLException error) {
                descartar(conexion);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "No se pudo verificar la ventana de mantenimiento.");
            }
        }

        @Override
        public boolean tryLock() {
            if (!local.tryLock()) return false;
            return intentar(false);
        }

        private boolean intentar(boolean esperar) {
            boolean adquirido = false;
            try {
                adquirido = adquirir(esperar);
                return adquirido;
            } finally {
                if (!adquirido) local.unlock();
            }
        }

        @Override
        public void lock() {
            local.lock();
            intentar(true);
        }

        @Override
        public void lockInterruptibly() throws InterruptedException {
            local.lockInterruptibly();
            intentar(true);
        }

        @Override
        public boolean tryLock(long tiempo, TimeUnit unidad) throws InterruptedException {
            return local.tryLock(tiempo, unidad) && intentar(false);
        }

        @Override
        public void unlock() {
            Permiso actual = permiso.get();
            if (actual == null) throw new IllegalMonitorStateException();
            try {
                if (--actual.profundidad == 0) {
                    permiso.remove();
                    Connection conexion = actual.conexion;
                    if (conexion != null) {
                        try (var consulta = conexion.createStatement()) {
                            consulta.setQueryTimeout(5);
                            consulta.execute("SELECT pg_advisory_unlock" + sufijo + "(721904315)");
                        } catch (SQLException error) {
                            descartar(conexion);
                            conexion = null;
                        } finally {
                            if (conexion != null) {
                                try { conexion.close(); } catch (SQLException error) { descartar(conexion); }
                            }
                        }
                    }
                }
            } finally {
                local.unlock();
            }
        }

        private void descartar(Connection conexion) {
            if (conexion == null) return;
            try {
                if (datos instanceof HikariDataSource pool) pool.evictConnection(conexion);
                else conexion.abort(Runnable::run);
            } catch (SQLException ignorado) {
                // La conexión se invalida antes de intentar devolverla al pool.
            } finally {
                try { conexion.close(); } catch (SQLException ignorado) { }
            }
        }

        @Override
        public Condition newCondition() {
            throw new UnsupportedOperationException();
        }
    }

    private static final class Permiso {
        private final Connection conexion;
        private int profundidad = 1;

        Permiso(Connection conexion) {
            this.conexion = conexion;
        }
    }
}
