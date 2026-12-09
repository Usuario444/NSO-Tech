package com.ecommerce.repository.jpa;

import com.ecommerce.model.entity.DetallePedido;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DetallePedidoRepository extends JpaRepository<DetallePedido, Integer> {
    List<DetallePedido> findByIdPedidoInOrderByIdDetalleAsc(Collection<Integer> pedidos);
}
