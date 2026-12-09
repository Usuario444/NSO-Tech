package com.ecommerce.service.respaldo;

import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.bson.BsonDocument;
import org.bson.BsonValue;
import org.bson.BsonArray;
import org.bson.Document;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

@Component
class MongoRespaldo {
    private static final String COLECCION = "clientes_info";
    private static final int TAMANO_LOTE = 100;
    private static final JsonWriterSettings BSON = JsonWriterSettings.builder().outputMode(JsonMode.EXTENDED).build();
    private final MongoTemplate origen;

    MongoRespaldo(MongoTemplate origen) {
        this.origen = origen;
    }

    com.mongodb.client.MongoClient conectar(String uri) {
        return com.mongodb.client.MongoClients.create(uri);
    }

    Long restauracionConfirmada(MongoDatabase destino, Path archivo, String huella) throws IOException {
        var marca = destino.getCollection("nso_restauracion").withReadConcern(com.mongodb.ReadConcern.MAJORITY)
                .find(new Document("_id", "actual")).first();
        if (marca == null) return null;
        if (!huella.equals(marca.getString("huella"))) throw new IOException("Atlas corresponde a otro respaldo.");
        String esperado;
        try (var lineas = Files.lines(archivo)) {
            esperado = firmaDocumentos(lineas.map(BsonDocument::parse));
        }
        try (var cursor = coleccion(destino).withReadConcern(com.mongodb.ReadConcern.MAJORITY).find().cursor()) {
            var documentos = java.util.stream.StreamSupport.stream(
                    java.util.Spliterators.spliteratorUnknownSize(cursor, 0), false);
            if (!esperado.equals(firmaDocumentos(documentos))) {
                throw new IOException("Los datos de Atlas difieren del respaldo.");
            }
        }
        return marca.getLong("perfiles");
    }

    static String firmaDocumentos(java.util.stream.Stream<BsonDocument> documentos) {
        try {
            var resumen = java.security.MessageDigest.getInstance("SHA-256");
            documentos.map(MongoRespaldo::ordenar).map(valor -> valor.asDocument().toJson(BSON))
                    .map(texto -> {
                        try {
                            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                                    .digest(texto.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                        } catch (java.security.NoSuchAlgorithmException error) {
                            throw new IllegalStateException(error);
                        }
                    }).sorted().forEach(texto -> resumen.update(texto.getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
            return java.util.HexFormat.of().formatHex(resumen.digest());
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static BsonValue ordenar(BsonValue valor) {
        if (valor.isDocument()) {
            var documento = new BsonDocument();
            valor.asDocument().keySet().stream().sorted()
                    .forEach(llave -> documento.put(llave, ordenar(valor.asDocument().get(llave))));
            return documento;
        }
        if (valor.isArray()) return new BsonArray(valor.asArray().stream().map(MongoRespaldo::ordenar).toList());
        return valor;
    }

    void registrarRestauracion(MongoDatabase destino, ClientSession sesion, String huella, long perfiles) {
        destino.getCollection("nso_restauracion").insertOne(sesion,
                new Document("_id", "actual").append("huella", huella).append("perfiles", perfiles));
    }

    void confirmar(ClientSession sesion) {
        for (int intento = 0; ; intento++) {
            try {
                sesion.commitTransaction();
                return;
            } catch (com.mongodb.MongoException error) {
                if (intento >= 2 || !error.hasErrorLabel("UnknownTransactionCommitResult")) throw error;
            }
        }
    }

    void exportar(Path archivo) throws IOException {
        try (var salida = Files.newBufferedWriter(archivo);
             var cursor = origen.getCollection(COLECCION).withDocumentClass(BsonDocument.class).find().iterator()) {
            while (cursor.hasNext()) {
                salida.write(cursor.next().toJson(BSON));
                salida.newLine();
            }
        }
    }

    private MongoCollection<BsonDocument> coleccion(MongoDatabase destino) {
        return destino.getCollection(COLECCION, BsonDocument.class);
    }

    boolean tieneDocumentos(MongoDatabase destino) {
        return coleccion(destino).find().limit(1).first() != null;
    }

    void prepararIndice(MongoDatabase destino) {
        coleccion(destino).createIndex(Indexes.ascending("id_cliente"), new IndexOptions().unique(true));
    }

    long restaurarEnTransaccion(Path archivo, MongoDatabase destino, ClientSession sesion) throws IOException {
        var perfiles = coleccion(destino);
        if (perfiles.find(sesion).limit(1).first() != null) {
            throw new IOException("El destino de Atlas ya contiene documentos.");
        }
        return insertar(archivo, perfiles, sesion);
    }

    private long insertar(Path archivo, MongoCollection<BsonDocument> perfiles, ClientSession sesion)
            throws IOException {
        long esperados = 0;
        try (var entrada = Files.newBufferedReader(archivo)) {
            List<BsonDocument> lote = new ArrayList<>(TAMANO_LOTE);
            String linea;
            while ((linea = entrada.readLine()) != null) {
                lote.add(BsonDocument.parse(linea));
                esperados++;
                if (lote.size() == TAMANO_LOTE) {
                    perfiles.insertMany(sesion, lote);
                    lote.clear();
                }
            }
            if (!lote.isEmpty()) perfiles.insertMany(sesion, lote);
        }
        long recuperados = perfiles.countDocuments(sesion);
        if (recuperados != esperados) throw new IOException("El conteo de MongoDB difiere del respaldo.");
        return recuperados;
    }
}
