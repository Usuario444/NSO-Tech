package com.ecommerce.service;

import com.ecommerce.model.document.ClienteInfo;
import com.ecommerce.model.document.Comentario;
import com.ecommerce.model.document.Preferencias;
import com.ecommerce.model.dto.ClienteInfoDTO;
import com.ecommerce.repository.jpa.PedidoRepository;
import com.ecommerce.repository.mongo.ClienteInfoRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClienteInfoService {
    private final ClienteService clientes;
    private final ClienteInfoRepository perfiles;
    private final PedidoRepository pedidos;
    private final MongoTemplate mongo;

    public ClienteInfoService(ClienteService clientes, ClienteInfoRepository perfiles, PedidoRepository pedidos,
                              MongoTemplate mongo) {
        this.clientes = clientes;
        this.perfiles = perfiles;
        this.pedidos = pedidos;
        this.mongo = mongo;
    }

    public ClienteInfoDTO obtener(Integer idCliente) {
        clientes.buscar(idCliente);
        return consultarPerfil(idCliente);
    }

    @Transactional
    public Comentario agregarComentario(Integer idCliente, ClienteInfoDTO.ComentarioSolicitud solicitud) {
        clientes.bloquear(idCliente);
        Integer idPedido = solicitud.idPedido();
        if (idPedido != null && !pedidos.existsByIdPedidoAndIdCliente(idPedido, idCliente)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No encontramos ese pedido en tus compras.");
        }
        Comentario comentario = new Comentario(solicitud.texto().strip(),
                Instant.now().truncatedTo(ChronoUnit.MILLIS), idPedido);
        actualizarPerfil(idCliente, new Update().push("comentarios", comentario));
        return comentario;
    }

    @Transactional
    public Preferencias guardarPreferencias(Integer idCliente, ClienteInfoDTO.PreferenciasSolicitud solicitud) {
        clientes.bloquear(idCliente);
        Preferencias preferencias = new Preferencias(solicitud.idioma().strip().toUpperCase(Locale.ROOT),
                solicitud.metodoPago().strip(), solicitud.notificaciones());
        actualizarPerfil(idCliente, new Update().set("preferencias", preferencias)
                .setOnInsert("comentarios", List.of()));
        return preferencias;
    }

    ClienteInfoDTO consultarPerfil(Integer idCliente) {
        return perfiles.findByIdCliente(idCliente).map(ClienteInfoDTO::desde)
                .orElseGet(() -> ClienteInfoDTO.sinPerfil(idCliente));
    }

    private void actualizarPerfil(Integer idCliente, Update update) {
        Query filtro = Query.query(Criteria.where("idCliente").is(idCliente));
        try {
            mongo.upsert(filtro, update, ClienteInfo.class);
        } catch (DuplicateKeyException ex) {
            // Una escritura concurrente pudo crear el perfil durante el upsert.
            if (mongo.updateFirst(filtro, update, ClienteInfo.class).getMatchedCount() == 0) {
                throw ex;
            }
        }
    }
}
