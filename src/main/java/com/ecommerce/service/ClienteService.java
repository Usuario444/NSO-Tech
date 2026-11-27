package com.ecommerce.service;

import com.ecommerce.model.dto.ClienteDTO;
import com.ecommerce.model.entity.Cliente;
import com.ecommerce.repository.jpa.ClienteRepository;
import com.ecommerce.repository.jpa.DetallePedidoRepository;
import com.ecommerce.repository.jpa.PedidoRepository;
import com.ecommerce.repository.mongo.ClienteInfoRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClienteService {
    private static final ZoneId ZONA_DE_NEGOCIO = ZoneId.of("America/Lima");
    private final ClienteRepository clientes;
    private final PedidoRepository pedidos;
    private final DetallePedidoRepository detalles;
    private final ClienteInfoRepository perfiles;

    public ClienteService(ClienteRepository clientes, PedidoRepository pedidos, DetallePedidoRepository detalles,
                          ClienteInfoRepository perfiles) {
        this.clientes = clientes;
        this.pedidos = pedidos;
        this.detalles = detalles;
        this.perfiles = perfiles;
    }

    public List<ClienteDTO> listar() {
        return clientes.findAllByOrderByNombreAscIdClienteAsc().stream().map(ClienteDTO::desde).toList();
    }

    public Cliente buscar(Integer idCliente) {
        return clientes.findById(idCliente)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El cliente no existe."));
    }

    Cliente bloquear(Integer idCliente) {
        return clientes.buscarParaBloquear(idCliente)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El cliente no existe."));
    }

    @Transactional
    public ClienteDTO crear(ClienteDTO.Solicitud solicitud) {
        String email = normalizarEmail(solicitud.email());
        verificarEmail(clientes.existsByEmail(email));
        Cliente cliente = new Cliente(solicitud.nombre().strip(), email, telefono(solicitud),
                LocalDate.now(ZONA_DE_NEGOCIO));
        return ClienteDTO.desde(clientes.save(cliente));
    }

    @Transactional
    public ClienteDTO actualizar(Integer idCliente, ClienteDTO.Solicitud solicitud) {
        Cliente cliente = buscar(idCliente);
        String email = normalizarEmail(solicitud.email());
        verificarEmail(clientes.existsByEmailAndIdClienteNot(email, idCliente));
        cliente.actualizar(solicitud.nombre().strip(), email, telefono(solicitud));
        return ClienteDTO.desde(cliente);
    }

    @Transactional
    public void eliminar(Integer idCliente) {
        Cliente cliente = bloquear(idCliente);
        detalles.eliminarPorCliente(idCliente);
        pedidos.eliminarPorCliente(idCliente);
        clientes.delete(cliente);
        clientes.flush();
        perfiles.deleteByIdCliente(idCliente);
    }

    private static String normalizarEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static String telefono(ClienteDTO.Solicitud solicitud) {
        return solicitud.telefono() == null || solicitud.telefono().isBlank() ? null : solicitud.telefono().strip();
    }

    private static void verificarEmail(boolean existe) {
        if (existe) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El correo ya pertenece a otro cliente.");
        }
    }
}
