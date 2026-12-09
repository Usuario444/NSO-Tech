package com.ecommerce.service.respaldo;

import static org.assertj.core.api.Assertions.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ArchivoRespaldoEntradasTest {
    private static final String CLAVE = "clave-solo-pruebas-offline-de-archivos";
    @TempDir Path carpeta;

    private byte[] zip(String nombre, int longitud) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var salida = new ZipOutputStream(bytes)) {
            salida.putNextEntry(new ZipEntry(nombre));
            salida.write(new byte[longitud]);
        }
        return bytes.toByteArray();
    }

    @ParameterizedTest
    @ValueSource(strings = {"../escape.txt", "/escape.txt", "C:/escape.txt", "..\\escape.txt", "carpeta/", "extra.txt"})
    void rechazaRutasNoPermitidasAntesDeExtraer(String nombre) throws IOException {
        assertThatThrownBy(() -> ArchivoRespaldo.validar(new ByteArrayInputStream(zip(nombre, 1)), carpeta, CLAVE))
                .isInstanceOf(IOException.class).hasMessageContaining("no admitido");
        try (var archivos = Files.list(carpeta)) { assertThat(archivos).isEmpty(); }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 31, 33, 100})
    void rechazaFirmasDeLongitudIncorrecta(int longitud) throws IOException {
        assertThatThrownBy(() -> ArchivoRespaldo.validar(new ByteArrayInputStream(
                zip("nso-respaldo-v1.hmac", longitud)), carpeta, CLAVE)).isInstanceOf(IOException.class);
    }

    @Test
    void rechazaEntradaDuplicada() throws IOException {
        var bytes = new ByteArrayOutputStream();
        String sustituto = "x".repeat(ArchivoRespaldo.POSTGRES.length());
        try (var zip = new ZipOutputStream(bytes)) {
            for (String nombre : List.of(ArchivoRespaldo.POSTGRES, sustituto)) {
                zip.putNextEntry(new ZipEntry(nombre));
                zip.write(1);
                zip.closeEntry();
            }
        }
        byte[] archivo = bytes.toByteArray();
        byte[] nombre = ArchivoRespaldo.POSTGRES.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        for (int i = 0; i <= archivo.length - nombre.length; i++) {
            if (archivo[i] == 'x' && new String(archivo, i, nombre.length,
                    java.nio.charset.StandardCharsets.US_ASCII).equals(sustituto)) {
                System.arraycopy(nombre, 0, archivo, i, nombre.length);
            }
        }
        assertThatThrownBy(() -> ArchivoRespaldo.validar(new ByteArrayInputStream(archivo), carpeta, CLAVE))
                .isInstanceOf(IOException.class).hasMessageContaining("no admitido");
    }

    @Test
    void rechazaZipIncompletoYClaveAjena() throws IOException {
        assertThatThrownBy(() -> ArchivoRespaldo.validar(new ByteArrayInputStream(new byte[0]), carpeta, CLAVE))
                .isInstanceOf(IOException.class);
        Files.writeString(carpeta.resolve(ArchivoRespaldo.POSTGRES), "sql");
        Files.writeString(carpeta.resolve(ArchivoRespaldo.MONGO), "bson");
        Path archivo = ArchivoRespaldo.empaquetar(carpeta, CLAVE);
        Path destino = Files.createDirectory(carpeta.resolve("destino"));
        assertThatThrownBy(() -> ArchivoRespaldo.validar(Files.newInputStream(archivo), destino, "otra-clave"))
                .isInstanceOf(IOException.class);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 42, 987654})
    void roundTripConDatosVaciosBinariosYUnicode(long semilla) throws IOException {
        byte[] sql = new byte[(int) (semilla % 8193)];
        new Random(semilla).nextBytes(sql);
        byte[] mongo = ("{\"texto\":\"á 漢字 😀 " + semilla + "\"}\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(carpeta.resolve(ArchivoRespaldo.POSTGRES), sql);
        Files.write(carpeta.resolve(ArchivoRespaldo.MONGO), mongo);
        String huella = ArchivoRespaldo.huella(carpeta);
        Path zip = ArchivoRespaldo.empaquetar(carpeta, CLAVE);
        Path destino = Files.createDirectory(carpeta.resolve("destino"));
        ArchivoRespaldo.validar(Files.newInputStream(zip), destino, CLAVE);
        assertThat(Files.readAllBytes(destino.resolve(ArchivoRespaldo.POSTGRES))).isEqualTo(sql);
        assertThat(Files.readAllBytes(destino.resolve(ArchivoRespaldo.MONGO))).isEqualTo(mongo);
        assertThat(ArchivoRespaldo.huella(destino)).isEqualTo(huella);
    }

    @Test
    void aceptaLimiteExactoYRechazaEmpaquetadoMayor() throws IOException {
        Path sql = carpeta.resolve(ArchivoRespaldo.POSTGRES);
        try (var archivo = new RandomAccessFile(sql.toFile(), "rw")) { archivo.setLength(96L * 1024 * 1024); }
        Files.writeString(carpeta.resolve(ArchivoRespaldo.MONGO), "");
        Path zip = ArchivoRespaldo.empaquetar(carpeta, CLAVE);
        Path destino = Files.createDirectory(carpeta.resolve("destino"));
        ArchivoRespaldo.validar(Files.newInputStream(zip), destino, CLAVE);
        assertThat(Files.size(destino.resolve(ArchivoRespaldo.POSTGRES))).isEqualTo(96L * 1024 * 1024);
        Files.writeString(carpeta.resolve(ArchivoRespaldo.MONGO), "x");
        assertThatThrownBy(() -> ArchivoRespaldo.empaquetar(carpeta, CLAVE)).isInstanceOf(IOException.class);
    }

    @Test
    void rechazaContenidoInfladoPorEncimaDelLimite() throws IOException {
        Path zip = carpeta.resolve("bomba.zip");
        try (var salida = new ZipOutputStream(Files.newOutputStream(zip))) {
            salida.putNextEntry(new ZipEntry(ArchivoRespaldo.POSTGRES));
            byte[] ceros = new byte[8192];
            for (int i = 0; i <= 96 * 1024 * 1024 / ceros.length; i++) salida.write(ceros);
        }
        Path destino = Files.createDirectory(carpeta.resolve("destino"));
        assertThatThrownBy(() -> ArchivoRespaldo.validar(Files.newInputStream(zip), destino, CLAVE))
                .isInstanceOf(IOException.class).hasMessageContaining("demasiado grande");
    }
}
