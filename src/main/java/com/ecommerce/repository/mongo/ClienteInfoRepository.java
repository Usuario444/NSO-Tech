package com.ecommerce.repository.mongo;

import com.ecommerce.model.document.ClienteInfo;
import com.ecommerce.model.document.Comentario;
import com.ecommerce.model.document.Preferencias;
import com.ecommerce.model.dto.PaginaDTO;
import java.util.List;
import java.util.Optional;
import org.bson.Document;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class ClienteInfoRepository {
    private final MongoTemplate mongo;

    public ClienteInfoRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Optional<ClienteInfo> findByIdCliente(Integer idCliente) {
        return Optional.ofNullable(mongo.findOne(porCliente(idCliente), ClienteInfo.class));
    }

    public Optional<ClienteInfo> resumen(Integer idCliente) {
        Query consulta = porCliente(idCliente);
        consulta.fields().exclude("comentarios");
        return Optional.ofNullable(mongo.findOne(consulta, ClienteInfo.class));
    }

    public PaginaDTO<Comentario> comentarios(Integer idCliente, int pagina, int limite) {
        var consulta = Aggregation.newAggregation(
                Aggregation.match(
                        Criteria.where("id_cliente").is(idCliente)),
                contexto -> new Document("$project", new Document("_id", 0)
                        .append("total", new Document("$size", new Document("$ifNull",
                                List.of("$comentarios", List.of()))))
                        .append("comentarios", new Document("$slice", List.of(
                                new Document("$reverseArray", new Document("$ifNull",
                                        List.of("$comentarios", List.of()))),
                                Math.multiplyExact(pagina, limite), limite)))));
        var datos = mongo.aggregate(consulta, "clientes_info", ComentariosPagina.class).getUniqueMappedResult();
        long total = datos == null ? 0 : datos.total();
        return new PaginaDTO<>(datos == null ? List.of() : datos.comentarios(),
                pagina, (int) ((total + limite - 1) / limite), total);
    }

    public record ComentariosPagina(long total, List<Comentario> comentarios) {}

    public void agregarComentario(Integer idCliente, Comentario comentario) {
        actualizar(idCliente, new Update().push("comentarios", comentario));
    }

    public void guardarPreferencias(Integer idCliente, Preferencias preferencias) {
        actualizar(idCliente, new Update().set("preferencias", preferencias));
    }

    private void actualizar(Integer idCliente, Update cambios) {
        Query cliente = porCliente(idCliente);
        try {
            mongo.upsert(cliente, cambios, ClienteInfo.class);
        } catch (DuplicateKeyException error) {
            // Otra solicitud pudo crear el perfil durante el upsert.
            if (mongo.updateFirst(cliente, cambios, ClienteInfo.class).getMatchedCount() == 0) {
                throw error;
            }
        }
    }

    private static Query porCliente(Integer idCliente) {
        return Query.query(Criteria.where("idCliente").is(idCliente));
    }
}
