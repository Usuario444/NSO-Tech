package com.ecommerce.service;

import com.ecommerce.model.document.Comentario;
import com.ecommerce.model.document.Preferencias;
import com.ecommerce.model.dto.ClienteInfoDTO;
import com.ecommerce.model.dto.PaginaDTO;
import com.ecommerce.repository.mongo.ClienteInfoRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class ClienteInfoService {
    private final ClienteService clientes;
    private final ClienteInfoRepository perfiles;

    public ClienteInfoService(ClienteService clientes, ClienteInfoRepository perfiles) {
        this.clientes = clientes;
        this.perfiles = perfiles;
    }

    public ClienteInfoDTO obtener(Integer idCliente) {
        clientes.buscar(idCliente);
        return consultarPerfil(idCliente);
    }

    public ClienteInfoDTO resumen(Integer idCliente) {
        clientes.buscar(idCliente);
        return perfiles.resumen(idCliente).map(ClienteInfoDTO::desde)
                .orElseGet(() -> ClienteInfoDTO.sinPerfil(idCliente));
    }

    public PaginaDTO<Comentario> comentarios(Integer idCliente, int pagina, int limite) {
        clientes.buscar(idCliente);
        return perfiles.comentarios(idCliente, pagina, limite);
    }

    ClienteInfoDTO consultarPerfil(Integer idCliente) {
        return perfiles.findByIdCliente(idCliente).map(ClienteInfoDTO::desde)
                .orElseGet(() -> ClienteInfoDTO.sinPerfil(idCliente));
    }

    public void registrarComentario(Integer idCliente, String texto) {
        clientes.buscar(idCliente);
        perfiles.agregarComentario(idCliente, new Comentario(texto.strip(), Instant.now()));
    }

    public void guardarPreferencias(Integer idCliente, Preferencias preferencias) {
        clientes.buscar(idCliente);
        perfiles.guardarPreferencias(idCliente, preferencias);
    }
}
