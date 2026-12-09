package com.ecommerce.controller;

import com.ecommerce.model.dto.ProductoDTO;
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
@RequestMapping("/api/productos")
public class ProductoController {
    private final ProductoService productos;

    public ProductoController(ProductoService productos) {
        this.productos = productos;
    }

    @GetMapping
    public List<ProductoDTO> listar() {
        return productos.listar();
    }

    @GetMapping("/conteo")
    public long contar() {
        return productos.contar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductoDTO crear(@Valid @RequestBody ProductoDTO.Solicitud solicitud) {
        return productos.crear(solicitud);
    }

    @PutMapping("/{idProducto}")
    public ProductoDTO actualizar(@PathVariable Integer idProducto,
                                   @Valid @RequestBody ProductoDTO.Solicitud solicitud) {
        return productos.actualizar(idProducto, solicitud);
    }
}
