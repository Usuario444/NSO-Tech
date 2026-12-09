import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.bson.BsonDocument;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;

class RespaldoMongo {
    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !("exportar".equals(args[0]) || "restaurar".equals(args[0]))) {
            throw new IllegalArgumentException("Uso: exportar|restaurar archivo.ndjson");
        }
        ConnectionString conexion = new ConnectionString(System.getenv("MONGODB_URI"));
        String base = conexion.getDatabase();
        if (base == null) {
            throw new IllegalArgumentException("La URI debe especificar una base.");
        }
        Path archivo = Path.of(args[1]);
        try (var cliente = MongoClients.create(conexion)) {
            MongoCollection<BsonDocument> perfiles = cliente.getDatabase(base)
                    .getCollection("clientes_info", BsonDocument.class);
            if ("exportar".equals(args[0])) {
                exportar(perfiles, archivo);
            } else {
                if (!base.startsWith("ecommerce_restore") || perfiles.find().first() != null) {
                    throw new IllegalArgumentException("Usa una base ecommerce_restore vacía.");
                }
                System.err.println("Restauración de laboratorio sin transacción: un fallo puede dejar datos parciales; usa un destino descartable.");
                try {
                    restaurar(perfiles, archivo);
                } catch (Exception error) {
                    System.err.println("Restauración incompleta o incierta. No reintentes sobre esta base: verifica y descarta el destino de laboratorio.");
                    throw new IllegalStateException("No se completó la restauración de laboratorio ("
                            + error.getClass().getSimpleName() + ").");
                }
            }
        }
    }

    private static void exportar(MongoCollection<BsonDocument> perfiles, Path archivo) throws Exception {
        var formato = JsonWriterSettings.builder().outputMode(JsonMode.EXTENDED).build();
        try (var salida = Files.newBufferedWriter(archivo, StandardOpenOption.CREATE_NEW);
             var cursor = perfiles.find().iterator()) {
            while (cursor.hasNext()) {
                salida.write(cursor.next().toJson(formato));
                salida.newLine();
            }
        }
    }

    private static void restaurar(MongoCollection<BsonDocument> perfiles, Path archivo) throws Exception {
        try (var lineas = Files.lines(archivo)) {
            var datos = lineas.filter(linea -> !linea.isBlank()).map(BsonDocument::parse).toList();
            perfiles.createIndex(Indexes.ascending("id_cliente"), new IndexOptions().unique(true));
            if (!datos.isEmpty()) {
                perfiles.insertMany(datos);
            }
            if (perfiles.countDocuments() != datos.size()) {
                throw new IllegalStateException("La cantidad restaurada difiere del respaldo.");
            }
            System.out.println("Perfiles restaurados: " + datos.size());
        }
    }
}
