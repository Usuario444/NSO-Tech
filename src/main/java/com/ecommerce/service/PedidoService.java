package com.ecommerce.service;

import com.ecommerce.model.dto.PedidoConDetalleDTO;
import com.ecommerce.model.dto.PedidoRequestDTO;
import com.ecommerce.model.entity.DetallePedido;
import com.ecommerce.model.entity.Pedido;
import com.ecommerce.model.entity.Producto;
import com.ecommerce.repository.jpa.DetallePedidoRepository;
import com.ecommerce.repository.jpa.PedidoRepository;
import com.ecommerce.repository.jpa.ProductoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PedidoService {
    private static final ZoneId ZONA_DE_NEGOCIO = ZoneId.of("America/Lima");
    private static final BigDecimal MAXIMO_IMPORTE = new BigDecimal("99999999.99");
    private final ClienteService clientes;
    private final ProductoRepository productos;
    private final PedidoRepository pedidos;
    private final DetallePedidoRepository detalles;

    public PedidoService(ClienteService clientes, ProductoRepository productos,
                         PedidoRepository pedidos, DetallePedidoRepository detalles) {
        this.clientes = clientes;
        this.productos = productos;
        this.pedidos = pedidos;
        this.detalles = detalles;
    }

    @Transactional
    public PedidoConDetalleDTO crear(PedidoRequestDTO solicitud) {
        clientes.buscar(solicitud.idCliente());
        List<Integer> idsProducto = solicitud.detalles().stream()
                .map(PedidoRequestDTO.Linea::idProducto).distinct().toList();
        if (idsProducto.size() != solicitud.detalles().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada producto debe ir en una sola línea.");
        }
        Map<Integer, Producto> catalogo = obtenerProductos(idsProducto);
        if (catalogo.size() != idsProducto.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Algún producto del pedido ya no está disponible.");
        }

        List<LineaCalculada> lineas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (PedidoRequestDTO.Linea item : solicitud.detalles()) {
            Producto producto = catalogo.get(item.idProducto());
            BigDecimal subtotal = producto.getPrecio().multiply(BigDecimal.valueOf(item.cantidad()));
            lineas.add(new LineaCalculada(producto, item.cantidad(), subtotal));
            total = total.add(subtotal);
        }
        if (total.compareTo(MAXIMO_IMPORTE) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El total supera el importe máximo permitido.");
        }

        Pedido pedido = pedidos.save(new Pedido(solicitud.idCliente(), LocalDate.now(ZONA_DE_NEGOCIO), total));
        List<DetallePedido> guardados = detalles.saveAll(lineas.stream().map(linea ->
                new DetallePedido(pedido.getIdPedido(), linea.producto().getIdProducto(), linea.cantidad(),
                        linea.producto().getPrecio(), linea.subtotal())).toList());
        return aDTO(pedido, guardados, catalogo);
    }

    @Transactional(readOnly = true)
    public List<PedidoConDetalleDTO> listar() {
        return aDTOs(pedidos.findAllByOrderByFechaPedidoDescIdPedidoDesc());
    }

    @Transactional(readOnly = true)
    public List<PedidoConDetalleDTO> listarPorCliente(Integer idCliente) {
        return aDTOs(pedidos.findByIdClienteOrderByFechaPedidoDescIdPedidoDesc(idCliente));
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

    private record LineaCalculada(Producto producto, int cantidad, BigDecimal subtotal) {
    }
}
