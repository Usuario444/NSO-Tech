package com.ecommerce;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

public class DestinoIntegracionAislado implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext contexto) {
        var entorno = contexto.getEnvironment();
        validar(System.getenv("BD2_TEST_TARGET"), entorno.getProperty("spring.datasource.url", ""),
                entorno.getProperty("spring.mongodb.uri", ""));
    }

    static void validar(String confirmacion, String postgres, String mongo) {
        if (!"aislado".equals(confirmacion)
                || !postgres.matches("^jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/ecommerce_test_[a-z0-9_]+(?:\\?[^#]*)?$")
                || !mongo.matches("^mongodb://127\\.0\\.0\\.1:[0-9]+/ecommerce_test_[a-z0-9_]+(?:\\?[^#]*)?$")) {
            throw new IllegalStateException("Integración bloqueada: confirma fixtures locales ecommerce_test_* con BD2_TEST_TARGET=aislado.");
        }
    }
}
