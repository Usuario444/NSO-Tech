package com.ecommerce.service;

import com.ecommerce.model.dto.ClienteDTO;
import com.ecommerce.model.dto.ClienteInfoDTO;
import com.ecommerce.model.dto.ClienteIntegradoDTO;
import com.ecommerce.model.dto.PedidoConDetalleDTO;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class IntegracionService {
    private final ClienteService clientes;
    private final PedidoService pedidos;
    private final ClienteInfoService perfiles;

    public IntegracionService(ClienteService clientes, PedidoService pedidos, ClienteInfoService perfiles) {
        this.clientes = clientes;
        this.pedidos = pedidos;
        this.perfiles = perfiles;
    }

    public ClienteIntegradoDTO consultar(Integer idCliente) {
        ClienteDTO cliente = ClienteDTO.desde(clientes.buscar(idCliente));
        List<PedidoConDetalleDTO> historial = pedidos.listarPorCliente(idCliente);
        BigDecimal total = historial.stream().map(PedidoConDetalleDTO::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        ClienteInfoDTO perfil = perfiles.consultarPerfil(idCliente);
        return new ClienteIntegradoDTO(cliente, historial, total, perfil.perfilRegistrado(),
                perfil.comentarios(), perfil.preferencias());
    }
}
