package com.ecommerce.service.respaldo;

import static org.assertj.core.api.Assertions.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class PermisosRestauracionTest {
    private Set<String> permisos(String sql) {
        Set<String> permisos = new TreeSet<>();
        for (String expresion : List.of("(?m)^(?:GRANT|REVOKE)[\\s\\S]*?;", "(?m)^SELECT format\\([\\s\\S]*?\\\\gexec")) {
            var coincidencias = Pattern.compile(expresion).matcher(sql);
            while (coincidencias.find()) {
                String sentencia = coincidencias.group();
                if (sentencia.contains("GRANT") || sentencia.startsWith("REVOKE")) {
                    permisos.add(sentencia.replaceAll("\\s+", "").toLowerCase(Locale.ROOT));
                }
            }
        }
        return permisos;
    }

    @Test
    void restauracionYPreparacionOtorganYRevocanLosMismosPermisos() throws Exception {
        String preparacion = Files.readString(Path.of("scripts/permisos_postgresql.sql")) + "\n"
                + Files.readString(Path.of("scripts/permisos_respaldo_postgresql.sql"));
        assertThat(permisos(PostgresRespaldo.PERMISOS)).hasSize(9).isEqualTo(permisos(preparacion));
    }
}
