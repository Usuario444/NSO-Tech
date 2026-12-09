package com.ecommerce.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.ecommerce.model.document.ClienteInfo;
import com.ecommerce.model.document.Comentario;
import com.ecommerce.repository.mongo.ClienteInfoRepository;
import java.time.Instant;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Query;

class ComentariosConsultaTest {
    @Test
    void resumenExcluyeComentariosEnMongo() {
        var mongo = mock(MongoTemplate.class);
        when(mongo.findOne(any(Query.class), eq(ClienteInfo.class)))
                .thenReturn(new ClienteInfo("perfil", 7, null, null));
        assertThat(new ClienteInfoRepository(mongo).resumen(7)).isPresent();
        var consulta = ArgumentCaptor.forClass(Query.class);
        verify(mongo).findOne(consulta.capture(), eq(ClienteInfo.class));
        assertThat(consulta.getValue().getFieldsObject()).containsEntry("comentarios", 0);
        assertThat(consulta.getValue().getQueryObject()).containsEntry("idCliente", 7);
    }

    @Test
    void comentariosAntiguosSiguenAccesiblesConEntregaLimitada() {
        var mongo = mock(MongoTemplate.class);
        var comentario = new Comentario("Histórico", Instant.EPOCH);
        when(mongo.aggregate(any(Aggregation.class), eq("clientes_info"), eq(ClienteInfoRepository.ComentariosPagina.class)))
                .thenReturn(new AggregationResults<>(List.of(new ClienteInfoRepository.ComentariosPagina(45, List.of(comentario))), new Document()));
        var pagina = new ClienteInfoRepository(mongo).comentarios(7, 2, 20);
        assertThat(pagina.elementos()).containsExactly(comentario);
        assertThat(pagina.total()).isEqualTo(45);
        assertThat(pagina.paginas()).isEqualTo(3);
        assertThat(pagina.pagina()).isEqualTo(2);
        var consulta = ArgumentCaptor.forClass(Aggregation.class);
        verify(mongo).aggregate(consulta.capture(), eq("clientes_info"), eq(ClienteInfoRepository.ComentariosPagina.class));
        var pipeline = consulta.getValue().toPipeline(Aggregation.DEFAULT_CONTEXT);
        assertThat(pipeline.getFirst().get("$match", Document.class)).containsEntry("id_cliente", 7);
        var seleccion = pipeline.getLast().get("$project", Document.class);
        var corte = seleccion.get("comentarios", Document.class).getList("$slice", Object.class);
        assertThat(corte.subList(1, 3)).containsExactly(40, 20);
        assertThat(corte.getFirst().toString()).contains("$reverseArray");
        assertThat(seleccion.get("total", Document.class)).containsKey("$size");
    }

    @Test
    void clienteSinPerfilTienePaginaVacia() {
        var mongo = mock(MongoTemplate.class);
        when(mongo.aggregate(any(Aggregation.class), eq("clientes_info"), eq(ClienteInfoRepository.ComentariosPagina.class)))
                .thenReturn(new AggregationResults<>(List.of(), new Document()));
        var pagina = new ClienteInfoRepository(mongo).comentarios(7, 0, 20);
        assertThat(pagina.total()).isZero();
        assertThat(pagina.paginas()).isZero();
        assertThat(pagina.elementos()).isEmpty();
    }
}
