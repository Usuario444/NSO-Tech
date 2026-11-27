package com.ecommerce.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccesoClienteService {
    private final JdbcTemplate sql;
    private final PasswordEncoder claves;
    private final ClienteService clientes;

    public AccesoClienteService(JdbcTemplate sql, PasswordEncoder claves, ClienteService clientes) {
        this.sql = sql;
        this.claves = claves;
        this.clientes = clientes;
    }

    public Optional<ClienteAutenticado> buscarPorCorreo(String correo) {
        return sql.query("""
                SELECT id_cliente, email, clave_cliente_hash FROM clientes
                WHERE email = ? AND clave_cliente_hash IS NOT NULL
                """, (fila, indice) -> new ClienteAutenticado(fila.getInt("id_cliente"),
                fila.getString("email"), fila.getString("clave_cliente_hash")),
                correo.strip().toLowerCase(Locale.ROOT)).stream().findFirst();
    }

    public void habilitar(Integer idCliente, String clave) {
        if (clave.isBlank() || clave.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Usa una contraseña de 12 caracteres o más y de hasta 72 bytes.");
        }
        int filas = sql.update("""
                UPDATE clientes SET clave_cliente_hash = ?
                WHERE id_cliente = ? AND clave_cliente_hash IS NULL
                """, claves.encode(clave), idCliente);
        if (filas == 0) {
            clientes.buscar(idCliente);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este cliente ya tiene acceso.");
        }
    }

    public static final class ClienteAutenticado extends User {
        private final Integer idCliente;

        public ClienteAutenticado(Integer idCliente, String correo, String hash) {
            super(correo, hash, AuthorityUtils.createAuthorityList("ROLE_CLIENTE"));
            this.idCliente = idCliente;
        }

        public Integer idCliente() {
            return idCliente;
        }
    }
}
