package com.ecommerce.service.respaldo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class PostgresRespaldoTest {
    @Test
    void importaDatosDeUnEsquemaExistenteEnOrdenDeClavesForaneas() throws IOException {
        String toc = """
                4; 0 103 TABLE DATA ecommerce detalle_pedido postgres
                3; 0 102 TABLE DATA ecommerce pedidos postgres
                7; 0 0 SEQUENCE SET ecommerce pedidos_id_pedido_seq postgres
                1; 0 100 TABLE DATA ecommerce clientes postgres
                2; 0 101 TABLE DATA ecommerce productos postgres
                9; 0 107 TABLE DATA public auditoria postgres
                """;
        assertThat(PostgresRespaldo.ordenarDatos(toc)).containsExactly(
                "1; 0 100 TABLE DATA ecommerce clientes postgres",
                "2; 0 101 TABLE DATA ecommerce productos postgres",
                "3; 0 102 TABLE DATA ecommerce pedidos postgres",
                "4; 0 103 TABLE DATA ecommerce detalle_pedido postgres",
                "7; 0 0 SEQUENCE SET ecommerce pedidos_id_pedido_seq postgres"
        );
    }

    @Test
    void rechazaUnRespaldoQueOmiteDetallePedido() {
        String toc = """
                1; 0 100 TABLE DATA ecommerce clientes postgres
                2; 0 101 TABLE DATA ecommerce productos postgres
                3; 0 102 TABLE DATA ecommerce pedidos postgres
                """;
        assertThatThrownBy(() -> PostgresRespaldo.ordenarDatos(toc)).isInstanceOf(IOException.class);
    }
}
