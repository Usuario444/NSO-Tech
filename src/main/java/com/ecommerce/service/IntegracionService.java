package com.ecommerce.service;

import com.ecommerce.model.dto.ClienteDTO;
import com.ecommerce.model.dto.ClienteInfoDTO;
import com.ecommerce.model.dto.ClienteIntegradoDTO;
import com.ecommerce.model.dto.PaginaDTO;
import com.ecommerce.model.dto.PedidoConDetalleDTO;
import java.math.BigDecimal;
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

    public ClienteIntegradoDTO consultar(Integer idCliente, int pagina) {
        return consultar(idCliente, pagina, false);
    }

    public ClienteIntegradoDTO consultar(Integer idCliente, int pagina, boolean resumen) {
        ClienteDTO cliente = ClienteDTO.desde(clientes.buscar(idCliente));
        var historial = pedidos.listarDeCliente(idCliente, pagina, 20);
        BigDecimal total = pedidos.sumarImportes(idCliente);
        ClienteInfoDTO perfil = resumen ? perfiles.resumen(idCliente) : perfiles.consultarPerfil(idCliente);
        return new ClienteIntegradoDTO(cliente, historial, total, perfil.perfilRegistrado(),
                perfil.comentarios(), perfil.preferencias());
    }

    public PaginaDTO<PedidoConDetalleDTO> historial(
            Integer idCliente, int pagina) {
        return pedidos.listar(idCliente, pagina, 20);
    }
}
