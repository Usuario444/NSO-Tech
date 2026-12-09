package com.ecommerce.service;

import com.ecommerce.model.dto.ProductoDTO;
import com.ecommerce.model.entity.Producto;
import com.ecommerce.repository.jpa.ProductoRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProductoService {
    private final ProductoRepository productos;

    public ProductoService(ProductoRepository productos) {
        this.productos = productos;
    }

    public List<ProductoDTO> listar() {
        return productos.findAllByOrderByNombreAscIdProductoAsc().stream().map(ProductoDTO::desde).toList();
    }

    public long contar() {
        return productos.count();
    }

    @Transactional
    public ProductoDTO crear(ProductoDTO.Solicitud solicitud) {
        return ProductoDTO.desde(productos.save(new Producto(solicitud.nombre().strip(), solicitud.precio())));
    }

    @Transactional
    public ProductoDTO actualizar(Integer idProducto, ProductoDTO.Solicitud solicitud) {
        Producto producto = productos.findById(idProducto)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El producto no existe."));
        producto.actualizar(solicitud.nombre().strip(), solicitud.precio());
        return ProductoDTO.desde(producto);
    }
}
