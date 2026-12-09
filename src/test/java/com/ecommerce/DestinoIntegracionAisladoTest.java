package com.ecommerce;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DestinoIntegracionAisladoTest {
    private static final String PG = "jdbc:postgresql://127.0.0.1:55432/ecommerce_test_ejecucion?sslmode=disable";
    private static final String MONGO = "mongodb://127.0.0.1:57017/ecommerce_test_ejecucion";

    @Test
    void permiteSoloFixturesConfirmados() {
        assertThatCode(() -> DestinoIntegracionAislado.validar("aislado", PG, MONGO)).doesNotThrowAnyException();
        assertThatThrownBy(() -> DestinoIntegracionAislado.validar(null, PG, MONGO)).isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"jdbc:postgresql://db.example.supabase.co:5432/postgres",
            "jdbc:postgresql://127.0.0.1:55432/ecommerce_db", "jdbc:postgresql://localhost:5432/ecommerce_test_x"})
    void bloqueaDestinosSqlCompartidos(String pg) {
        assertThatThrownBy(() -> DestinoIntegracionAislado.validar("aislado", pg, MONGO))
                .isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mongodb+srv://cluster.mongodb.net/ecommerce_db", "mongodb://127.0.0.1:57017/ecommerce_db",
            "mongodb://127.0.0.1:57017,remote:27017/ecommerce_test_x"})
    void bloqueaDestinosMongoCompartidos(String mongo) {
        assertThatThrownBy(() -> DestinoIntegracionAislado.validar("aislado", PG, mongo))
                .isInstanceOf(IllegalStateException.class);
    }
}
