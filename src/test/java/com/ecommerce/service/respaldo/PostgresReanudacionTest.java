package com.ecommerce.service.respaldo;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PostgresReanudacionTest {
    @TempDir Path trabajo;
    private static final String HUELLA = "a".repeat(64);

    private PostgresRespaldo postgres(String marca, String firmaActual) throws IOException {
        var postgres = spy(new PostgresRespaldo("", "", "", "", "", ""));
        doAnswer(invocacion -> {
            String sql = invocacion.getArgument(1);
            if (sql.contains("to_regclass")) return "t";
            if (sql.startsWith("SELECT huella")) return marca;
            if (sql.startsWith("SELECT firma")) return "firma-original";
            if (sql.contains("row_to_json")) return firmaActual;
            return "1|2|3|4";
        }).when(postgres).consultaNube(any(), anyString());
        return postgres;
    }

    @Test
    void marcaLigadaAlArchivoYDatosInmutablesPermiteReanudar() throws IOException {
        assertThat(postgres(HUELLA, "firma-original").restauracionConfirmada(trabajo, HUELLA))
                .containsEntry("clientes", 1L).containsEntry("detalle_pedido", 4L);
    }

    @Test
    void cambiosEnDatosOEnArchivoImpidenReanudar() throws IOException {
        assertThatThrownBy(() -> postgres("b".repeat(64), "firma-original").restauracionConfirmada(trabajo, HUELLA))
                .isInstanceOf(IOException.class).hasMessageContaining("otro respaldo");
        assertThatThrownBy(() -> postgres(HUELLA, "datos-distintos").restauracionConfirmada(trabajo, HUELLA))
                .isInstanceOf(IOException.class).hasMessageContaining("cambiaron");
    }

    @Test
    void ausenciaDeMarcaEsUnaRestauracionNueva() throws IOException {
        var postgres = postgres("", "");
        assertThat(postgres.restauracionConfirmada(trabajo, HUELLA)).isNull();
        doReturn("f").when(postgres).consultaNube(eq(trabajo), contains("to_regclass"));
        assertThat(postgres.restauracionConfirmada(trabajo, HUELLA)).isNull();
    }

    @Test
    void datosPermisosYMarcaSeEnvianEnLaMismaTransaccionSql() throws IOException {
        var postgres = spy(new PostgresRespaldo("jdbc:postgresql://fixture.supabase.co:5432/postgres?sslmode=verify-full",
                "", "", "", "restaurador", "clave-offline"));
        doAnswer(invocacion -> {
            String herramienta = invocacion.getArgument(0);
            String[] opciones = (String[]) invocacion.getRawArguments()[4];
            if (herramienta.equals("pg_restore") && java.util.List.of(opciones).contains("--list")) {
                return """
                        1; 0 100 TABLE DATA ecommerce clientes postgres
                        2; 0 101 TABLE DATA ecommerce productos postgres
                        3; 0 102 TABLE DATA ecommerce pedidos postgres
                        4; 0 103 TABLE DATA ecommerce detalle_pedido postgres
                        """;
            }
            if (herramienta.equals("psql")) {
                assertThat(opciones).contains("--single-transaction", "--file=" + trabajo.resolve("control.sql"),
                        "--file=" + trabajo.resolve("nube.sql"), "--file=" + trabajo.resolve("permisos.sql"));
                assertThat(java.nio.file.Files.readString(trabajo.resolve("control.sql")))
                        .contains("ACCESS EXCLUSIVE MODE", "El destino contiene registros");
                assertThat(java.nio.file.Files.readString(trabajo.resolve("permisos.sql")))
                        .contains("INSERT INTO nso_respaldo.restauracion", HUELLA, "row_to_json");
            }
            return "1|2|3|4";
        }).when(postgres).ejecutar(anyString(), anyString(), anyString(), any(), any(String[].class));
        assertThat(postgres.restaurarNube(trabajo.resolve("postgresql.dump"), PostgresRespaldo.EstadoNube.VACIO, HUELLA))
                .containsEntry("clientes", 1L);
    }
}
