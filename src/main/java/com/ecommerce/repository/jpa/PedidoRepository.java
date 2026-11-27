package com.ecommerce.repository.jpa;

import com.ecommerce.model.entity.Pedido;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;

public interface PedidoRepository extends JpaRepository<Pedido, Integer> {
    List<Pedido> findAllByOrderByFechaPedidoDescIdPedidoDesc();
    List<Pedido> findByIdClienteOrderByFechaPedidoDescIdPedidoDesc(Integer idCliente);
    boolean existsByIdPedidoAndIdCliente(Integer idPedido, Integer idCliente);

    @Modifying
    @Query("delete from Pedido p where p.idCliente = :idCliente")
    void eliminarPorCliente(@Param("idCliente") Integer idCliente);
}
