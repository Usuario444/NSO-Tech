package com.ecommerce.controller;

import com.ecommerce.model.dto.PedidoConDetalleDTO;
import com.ecommerce.model.dto.PedidoRequestDTO;
import com.ecommerce.model.dto.ProductoDTO;
import com.ecommerce.service.PedidoService;
import com.ecommerce.service.ProductoService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PedidoController {
    private final PedidoService pedidos;
    private final ProductoService productos;

    public PedidoController(PedidoService pedidos, ProductoService productos) {
        this.pedidos = pedidos;
        this.productos = productos;
    }

    @GetMapping("/pedidos")
    public List<PedidoConDetalleDTO> pedidos() {
        return pedidos.listar();
    }

    @PostMapping("/pedidos")
    @ResponseStatus(HttpStatus.CREATED)
    public PedidoConDetalleDTO registrar(@Valid @RequestBody PedidoRequestDTO solicitud) {
        return pedidos.crear(solicitud);
    }

    @GetMapping("/productos")
    public List<ProductoDTO> productos() {
        return productos.listar();
    }

    @PostMapping("/productos")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductoDTO crearProducto(@Valid @RequestBody ProductoDTO.Solicitud solicitud) {
        return productos.crear(solicitud);
    }

    @PutMapping("/productos/{idProducto}")
    public ProductoDTO actualizarProducto(@PathVariable Integer idProducto,
                                          @Valid @RequestBody ProductoDTO.Solicitud solicitud) {
        return productos.actualizar(idProducto, solicitud);
    }
}
