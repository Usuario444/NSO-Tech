package com.ecommerce.controller;

import com.ecommerce.model.document.Comentario;
import com.ecommerce.model.document.Preferencias;
import com.ecommerce.model.dto.ClienteInfoDTO;
import com.ecommerce.model.dto.PedidoConDetalleDTO;
import com.ecommerce.service.AccesoClienteService.ClienteAutenticado;
import com.ecommerce.service.ClienteInfoService;
import com.ecommerce.service.ClienteService;
import com.ecommerce.service.PedidoService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mi-perfil")
public class MiPerfilController {
    private final ClienteInfoService perfiles;
    private final ClienteService clientes;
    private final PedidoService pedidos;

    public MiPerfilController(ClienteInfoService perfiles, ClienteService clientes, PedidoService pedidos) {
        this.perfiles = perfiles;
        this.clientes = clientes;
        this.pedidos = pedidos;
    }

    @GetMapping
    public ClienteInfoDTO consultar(@AuthenticationPrincipal ClienteAutenticado cliente) {
        return perfiles.obtener(cliente.idCliente());
    }

    @GetMapping("/pedidos")
    public List<PedidoConDetalleDTO> compras(@AuthenticationPrincipal ClienteAutenticado cliente) {
        clientes.buscar(cliente.idCliente());
        return pedidos.listarPorCliente(cliente.idCliente());
    }

    @PostMapping("/comentarios")
    @ResponseStatus(HttpStatus.CREATED)
    public Comentario comentar(@AuthenticationPrincipal ClienteAutenticado cliente,
                               @Valid @RequestBody ClienteInfoDTO.ComentarioSolicitud solicitud) {
        return perfiles.agregarComentario(cliente.idCliente(), solicitud);
    }

    @PutMapping("/preferencias")
    public Preferencias guardarPreferencias(@AuthenticationPrincipal ClienteAutenticado cliente,
                                            @Valid @RequestBody ClienteInfoDTO.PreferenciasSolicitud solicitud) {
        return perfiles.guardarPreferencias(cliente.idCliente(), solicitud);
    }
}
