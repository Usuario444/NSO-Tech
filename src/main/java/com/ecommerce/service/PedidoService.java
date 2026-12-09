package com.ecommerce.service;

import com.ecommerce.model.dto.PaginaDTO;
import com.ecommerce.model.dto.ActividadPedidoDTO;
import com.ecommerce.model.dto.PedidoConDetalleDTO;
import com.ecommerce.model.entity.DetallePedido;
import com.ecommerce.model.entity.Pedido;
import com.ecommerce.model.entity.Producto;
import com.ecommerce.repository.jpa.DetallePedidoRepository;
import com.ecommerce.repository.jpa.PedidoRepository;
import com.ecommerce.repository.jpa.ProductoRepository;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PedidoService {
    private final ClienteService clientes;
    private final ProductoRepository productos;
    private final PedidoRepository pedidos;
    private final DetallePedidoRepository detalles;

    public PedidoService(ClienteService clientes, ProductoRepository productos, PedidoRepository pedidos,
                         DetallePedidoRepository detalles) {
        this.clientes = clientes;
        this.productos = productos;
        this.pedidos = pedidos;
        this.detalles = detalles;
    }

    @Transactional(readOnly = true)
    public PaginaDTO<PedidoConDetalleDTO> listar(Integer idCliente, int pagina, int limite) {
        if (idCliente != null) {
            clientes.buscar(idCliente);
        }
        return listarSinValidarCliente(idCliente, pagina, limite);
    }

    @Transactional(readOnly = true)
    PaginaDTO<PedidoConDetalleDTO> listarDeCliente(Integer idCliente, int pagina, int limite) {
        return listarSinValidarCliente(idCliente, pagina, limite);
    }

    private PaginaDTO<PedidoConDetalleDTO> listarSinValidarCliente(Integer idCliente, int pagina, int limite) {
        var orden = PageRequest.of(pagina, limite, Sort.by(Sort.Direction.DESC, "fechaPedido", "idPedido"));
        var resultados = idCliente == null ? pedidos.findAll(orden) : pedidos.findByIdCliente(idCliente, orden);
        return new PaginaDTO<>(aDTOs(resultados.getContent()), resultados.getNumber(),
                resultados.getTotalPages(), resultados.getTotalElements());
    }

    @Transactional(readOnly = true)
    public BigDecimal sumarImportes(Integer idCliente) {
        BigDecimal total = idCliente == null ? pedidos.sumarImportes() : pedidos.sumarImportes(idCliente);
        return total == null ? BigDecimal.ZERO : total;
    }

    @Transactional(readOnly = true)
    public PaginaDTO<ActividadPedidoDTO> actividadReciente() {
        return PaginaDTO.desde(pedidos.actividad(PageRequest.of(0, 8,
                Sort.by(Sort.Direction.DESC, "fechaPedido", "idPedido"))));
    }

    private List<PedidoConDetalleDTO> aDTOs(List<Pedido> resultados) {
        if (resultados.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = resultados.stream().map(Pedido::getIdPedido).toList();
        List<DetallePedido> items = detalles.findByIdPedidoInOrderByIdDetalleAsc(ids);
        Map<Integer, List<DetallePedido>> porPedido = items.stream()
                .collect(Collectors.groupingBy(DetallePedido::getIdPedido));
        Map<Integer, Producto> catalogo = obtenerProductos(items.stream()
                .map(DetallePedido::getIdProducto).distinct().toList());
        return resultados.stream()
                .map(pedido -> aDTO(pedido, porPedido.getOrDefault(pedido.getIdPedido(), List.of()), catalogo))
                .toList();
    }

    private Map<Integer, Producto> obtenerProductos(Collection<Integer> ids) {
        return productos.findAllById(ids).stream()
                .collect(Collectors.toMap(Producto::getIdProducto, Function.identity()));
    }

    private static PedidoConDetalleDTO aDTO(Pedido pedido, List<DetallePedido> items,
                                            Map<Integer, Producto> catalogo) {
        List<PedidoConDetalleDTO.Detalle> detalle = items.stream().map(item -> new PedidoConDetalleDTO.Detalle(
                item.getIdDetalle(), item.getIdProducto(), catalogo.get(item.getIdProducto()).getNombre(),
                item.getCantidad(), item.getPrecioUnitario(), item.getSubtotal())).toList();
        return new PedidoConDetalleDTO(pedido.getIdPedido(), pedido.getIdCliente(), pedido.getFechaPedido(),
                pedido.getTotal(), detalle);
    }
}
