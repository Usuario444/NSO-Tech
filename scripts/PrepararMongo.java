import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.UpdateOptions;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bson.BsonArray;
import org.bson.BsonDocument;

class PrepararMongo {
    public static void main(String[] args) throws Exception {
        ConnectionString conexion = new ConnectionString(System.getenv("MONGODB_URI"));
        if (!"ecommerce_db".equals(conexion.getDatabase())) {
            throw new IllegalArgumentException("MONGODB_URI debe especificar la base ecommerce_db.");
        }
        try (var cliente = MongoClients.create(conexion)) {
            MongoCollection<BsonDocument> perfiles = cliente.getDatabase(conexion.getDatabase())
                    .getCollection("clientes_info", BsonDocument.class);
            perfiles.createIndex(Indexes.ascending("id_cliente"), new IndexOptions().unique(true));
            BsonArray datos = BsonArray.parse(Files.readString(Path.of("scripts/demo_perfiles.json")));
            for (var dato : datos) {
                BsonDocument perfil = dato.asDocument();
                perfiles.updateOne(new BsonDocument("id_cliente", perfil.getInt32("id_cliente")),
                        new BsonDocument("$setOnInsert", perfil), new UpdateOptions().upsert(true));
            }
        }
    }
}
