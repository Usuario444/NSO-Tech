package com.ecommerce.service;

import com.ecommerce.model.dto.ClienteDTO;
import com.ecommerce.model.dto.PaginaDTO;
import com.ecommerce.model.entity.Cliente;
import com.ecommerce.repository.jpa.ClienteRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClienteService {
    private final ClienteRepository clientes;

    public ClienteService(ClienteRepository clientes) {
        this.clientes = clientes;
    }

    public PaginaDTO<ClienteDTO> listar(String buscar, int pagina, int limite) {
        String termino = buscar.strip();
        if (termino.isEmpty()) {
            var orden = PageRequest.of(pagina, limite, Sort.by("nombre", "idCliente"));
            return PaginaDTO.desde(clientes.findAll(orden).map(ClienteDTO::desde));
        }
        Integer idCliente = extraerId(termino);
        if (idCliente != null) {
            String texto = termino.startsWith("#") ? termino.substring(1).strip() : termino;
            return PaginaDTO.desde(clientes.buscarPorTextoOId(texto, idCliente, PageRequest.of(pagina, limite))
                    .map(ClienteDTO::desde));
        }
        var orden = PageRequest.of(pagina, limite, Sort.by("nombre", "idCliente"));
        return PaginaDTO.desde(
                clientes.findByNombreContainingIgnoreCaseOrEmailContainingIgnoreCase(termino, termino, orden)
                        .map(ClienteDTO::desde));
    }

    private static Integer extraerId(String termino) {
        String texto = termino.startsWith("#") ? termino.substring(1).strip() : termino;
        if (texto.isEmpty() || !texto.chars().allMatch(Character::isDigit)) {
            return null;
        }
        try {
            int id = Integer.parseInt(texto);
            return id >= 1 ? id : null;
        } catch (NumberFormatException error) {
            return null;
        }
    }

    public Cliente buscar(Integer idCliente) {
        return clientes.findById(idCliente)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El cliente no existe."));
    }
}
