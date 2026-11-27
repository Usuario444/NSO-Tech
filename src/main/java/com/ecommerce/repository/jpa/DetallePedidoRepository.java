package com.ecommerce.repository.jpa;

import com.ecommerce.model.entity.DetallePedido;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DetallePedidoRepository extends JpaRepository<DetallePedido, Integer> {
    List<DetallePedido> findByIdPedidoInOrderByIdDetalleAsc(Collection<Integer> pedidos);

    @Modifying
    @Query("delete from DetallePedido d where d.idPedido in (select p.idPedido from Pedido p where p.idCliente = :idCliente)")
    void eliminarPorCliente(@Param("idCliente") Integer idCliente);
}
