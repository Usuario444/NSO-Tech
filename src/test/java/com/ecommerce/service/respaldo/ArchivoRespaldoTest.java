package com.ecommerce.service.respaldo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArchivoRespaldoTest {
    private static final String CLAVE = "clave-determinista-para-pruebas-nso-tech";

    @TempDir
    Path carpeta;

    @Test
    void recuperaElParOriginalYRechazaUnCambioPosteriorALaFirma() throws IOException {
        Path origen = Files.createDirectory(carpeta.resolve("origen"));
        Files.writeString(origen.resolve(ArchivoRespaldo.POSTGRES), "copia sql");
        Files.writeString(origen.resolve(ArchivoRespaldo.MONGO), "copia bson");
        Path zip = ArchivoRespaldo.empaquetar(origen, CLAVE);
        Path destino = Files.createDirectory(carpeta.resolve("valido"));
        ArchivoRespaldo.validar(Files.newInputStream(zip), destino, CLAVE);
        assertThat(destino.resolve(ArchivoRespaldo.POSTGRES)).hasContent("copia sql");
        assertThat(destino.resolve(ArchivoRespaldo.MONGO)).hasContent("copia bson");

        var modificado = new ByteArrayOutputStream();
        try (var entrada = new ZipInputStream(Files.newInputStream(zip));
             var salida = new ZipOutputStream(modificado)) {
            ZipEntry parte;
            while ((parte = entrada.getNextEntry()) != null) {
                salida.putNextEntry(new ZipEntry(parte.getName()));
                entrada.transferTo(salida);
                if (parte.getName().equals(ArchivoRespaldo.MONGO)) salida.write('!');
                salida.closeEntry();
            }
        }

        Path alterado = Files.createDirectory(carpeta.resolve("alterado"));
        assertThatThrownBy(() -> ArchivoRespaldo.validar(
                new java.io.ByteArrayInputStream(modificado.toByteArray()), alterado, CLAVE))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("no es un respaldo válido");
    }
}
