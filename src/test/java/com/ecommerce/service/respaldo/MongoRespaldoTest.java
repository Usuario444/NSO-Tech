package com.ecommerce.service.respaldo;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.mongodb.*;
import com.mongodb.client.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.stream.Stream;
import org.bson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.mongodb.core.MongoTemplate;

class MongoRespaldoTest {
    @TempDir Path carpeta;

    @Test
    void reintentaSoloElCommitConResultadoDesconocido() {
        var mongo = new MongoRespaldo(mock(MongoTemplate.class));
        var sesion = mock(ClientSession.class);
        var incierto = new MongoException("respuesta incierta");
        incierto.addLabel("UnknownTransactionCommitResult");
        doThrow(incierto).doThrow(incierto).doNothing().when(sesion).commitTransaction();
        mongo.confirmar(sesion);
        verify(sesion, times(3)).commitTransaction();
        verify(sesion, never()).startTransaction();
    }

    @Test
    void limitaReintentosYPropagaErroresDeCommit() {
        var mongo = new MongoRespaldo(mock(MongoTemplate.class));
        var sesion = mock(ClientSession.class);
        var incierto = new MongoException("respuesta incierta");
        incierto.addLabel("UnknownTransactionCommitResult");
        doThrow(incierto).when(sesion).commitTransaction();
        assertThatThrownBy(() -> mongo.confirmar(sesion)).isSameAs(incierto);
        verify(sesion, times(3)).commitTransaction();
        reset(sesion);
        var fallo = new MongoException("fallo definido");
        doThrow(fallo).when(sesion).commitTransaction();
        assertThatThrownBy(() -> mongo.confirmar(sesion)).isSameAs(fallo);
        verify(sesion).commitTransaction();
    }

    @Test
    void firmaIgnoraOrdenDeCamposYFilasPeroDetectaCambiosYDuplicados() {
        var a = BsonDocument.parse("{_id:1, preferencias:{a:1,b:2}}");
        var b = BsonDocument.parse("{_id:2, comentarios:[1,2]}");
        String firma = MongoRespaldo.firmaDocumentos(Stream.of(a, b));
        assertThat(MongoRespaldo.firmaDocumentos(Stream.of(b, BsonDocument.parse("{preferencias:{b:2,a:1},_id:1}"))))
                .isEqualTo(firma);
        assertThat(MongoRespaldo.firmaDocumentos(Stream.of(a, a))).isNotEqualTo(firma);
        assertThat(MongoRespaldo.firmaDocumentos(Stream.of(a, BsonDocument.parse("{_id:2,comentarios:[2,1]}"))))
                .isNotEqualTo(firma);
    }

    @Test
    @SuppressWarnings("unchecked")
    void verificaLosDocumentosAdemasDeLaMarcaYRechazaCambios() throws IOException {
        var mongo = new MongoRespaldo(mock(MongoTemplate.class));
        var destino = mock(MongoDatabase.class);
        MongoCollection<Document> marcas = mock(MongoCollection.class);
        MongoCollection<BsonDocument> perfiles = mock(MongoCollection.class);
        FindIterable<Document> busqueda = mock(FindIterable.class);
        FindIterable<BsonDocument> filas = mock(FindIterable.class);
        MongoCursor<BsonDocument> cursor = mock(MongoCursor.class, CALLS_REAL_METHODS);
        when(destino.getCollection("nso_restauracion")).thenReturn(marcas);
        when(marcas.withReadConcern(ReadConcern.MAJORITY)).thenReturn(marcas);
        when(marcas.find(any(Document.class))).thenReturn(busqueda);
        when(busqueda.first()).thenReturn(new Document("huella", "original").append("perfiles", 1L));
        when(destino.getCollection("clientes_info", BsonDocument.class)).thenReturn(perfiles);
        when(perfiles.withReadConcern(ReadConcern.MAJORITY)).thenReturn(perfiles);
        when(perfiles.find()).thenReturn(filas);
        when(filas.cursor()).thenReturn(cursor);
        when(cursor.hasNext()).thenReturn(true, false);
        when(cursor.next()).thenReturn(BsonDocument.parse("{_id:1,nombre:'original'}"));
        Path archivo = carpeta.resolve("mongo.ndjson");
        Files.writeString(archivo, "{_id:1,nombre:'original'}\n");
        assertThat(mongo.restauracionConfirmada(destino, archivo, "original")).isEqualTo(1L);
        when(cursor.hasNext()).thenReturn(true, false);
        when(cursor.next()).thenReturn(BsonDocument.parse("{_id:1,nombre:'cambiado'}"));
        assertThatThrownBy(() -> mongo.restauracionConfirmada(destino, archivo, "original"))
                .isInstanceOf(IOException.class).hasMessageContaining("difieren");
        assertThatThrownBy(() -> mongo.restauracionConfirmada(destino, archivo, "otro"))
                .isInstanceOf(IOException.class).hasMessageContaining("otro respaldo");
        verify(perfiles, never()).insertMany(anyList());
    }
}
