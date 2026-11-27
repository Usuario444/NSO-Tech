package com.ecommerce.repository.jpa;

import com.ecommerce.model.entity.Producto;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductoRepository extends JpaRepository<Producto, Integer> {
    List<Producto> findAllByOrderByNombreAscIdProductoAsc();
}
