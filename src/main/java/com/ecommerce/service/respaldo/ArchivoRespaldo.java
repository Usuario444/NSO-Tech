package com.ecommerce.service.respaldo;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class ArchivoRespaldo {
    static final String POSTGRES = "postgresql.dump";
    static final String MONGO = "mongodb.ndjson";
    private static final String FIRMA = "nso-respaldo-v1.hmac";
    private static final long MAXIMO = 96L * 1024 * 1024;
    private static final List<String> DATOS = List.of(POSTGRES, MONGO);

    private ArchivoRespaldo() {}

    static String huella(Path trabajo) throws IOException {
        try {
            MessageDigest resumen = MessageDigest.getInstance("SHA-256");
            for (String nombre : DATOS) {
                MessageDigest parte = MessageDigest.getInstance("SHA-256");
                try (InputStream entrada = Files.newInputStream(trabajo.resolve(nombre))) {
                    byte[] buffer = new byte[8192];
                    int bytes;
                    while ((bytes = entrada.read(buffer)) != -1) parte.update(buffer, 0, bytes);
                }
                resumen.update(parte.digest());
            }
            return java.util.HexFormat.of().formatHex(resumen.digest());
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException(error);
        }
    }

    static Path empaquetar(Path trabajo, String clave) throws IOException {
        if (Files.size(trabajo.resolve(POSTGRES)) + Files.size(trabajo.resolve(MONGO)) > MAXIMO) {
            throw new IOException("El respaldo supera el límite de almacenamiento.");
        }
        Path archivo = trabajo.resolve("nso-tech.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(archivo))) {
            for (String nombre : DATOS) {
                zip.putNextEntry(new ZipEntry(nombre));
                Files.copy(trabajo.resolve(nombre), zip);
                zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry(FIRMA));
            zip.write(firmar(trabajo, clave));
            zip.closeEntry();
        }
        return archivo;
    }

    static void validar(InputStream archivo, Path trabajo, String clave) throws IOException {
        Set<String> presentes = new HashSet<>();
        long restante = MAXIMO;
        byte[] firma = null;
        try (var zip = new ZipInputStream(archivo)) {
            ZipEntry entrada;
            byte[] buffer = new byte[8192];
            while ((entrada = zip.getNextEntry()) != null) {
                String nombre = entrada.getName();
                if (entrada.isDirectory() || (!DATOS.contains(nombre) && !FIRMA.equals(nombre))
                        || !presentes.add(nombre)) {
                    throw new IOException("Contenido ZIP no admitido.");
                }
                if (FIRMA.equals(nombre)) {
                    firma = zip.readNBytes(33);
                    if (firma.length != 32) throw new IOException("Firma de respaldo incorrecta.");
                } else {
                    try (var salida = Files.newOutputStream(trabajo.resolve(nombre))) {
                        int bytes;
                        while ((bytes = zip.read(buffer)) != -1) {
                            restante -= bytes;
                            if (restante < 0) throw new IOException("Contenido ZIP demasiado grande.");
                            salida.write(buffer, 0, bytes);
                        }
                    }
                }
                zip.closeEntry();
            }
        }
        if (firma == null || !presentes.containsAll(DATOS)
                || !MessageDigest.isEqual(firma, firmar(trabajo, clave))) {
            throw new IOException("El archivo no es un respaldo válido para esta instalación.");
        }
    }

    private static byte[] firmar(Path trabajo, String clave) throws IOException {
        try {
            Mac firma = Mac.getInstance("HmacSHA256");
            firma.init(new SecretKeySpec(clave.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            for (String nombre : DATOS) {
                MessageDigest resumen = MessageDigest.getInstance("SHA-256");
                try (InputStream entrada = Files.newInputStream(trabajo.resolve(nombre))) {
                    byte[] buffer = new byte[8192];
                    int bytes;
                    while ((bytes = entrada.read(buffer)) != -1) resumen.update(buffer, 0, bytes);
                }
                firma.update(resumen.digest());
            }
            return firma.doFinal();
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("No se pudo autenticar el respaldo.", error);
        }
    }
}
