package com.ecommerce.repository.jpa;

import com.ecommerce.model.entity.Pedido;
import com.ecommerce.model.dto.ActividadPedidoDTO;
import java.math.BigDecimal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PedidoRepository extends JpaRepository<Pedido, Integer> {
    @Query("select new com.ecommerce.model.dto.ActividadPedidoDTO(p.idPedido, p.idCliente, p.fechaPedido, p.total) from Pedido p")
    Page<ActividadPedidoDTO> actividad(Pageable pagina);

    Page<Pedido> findByIdCliente(Integer idCliente, Pageable pagina);

    @Query("select sum(p.total) from Pedido p")
    BigDecimal sumarImportes();

    @Query("select sum(p.total) from Pedido p where p.idCliente = :idCliente")
    BigDecimal sumarImportes(Integer idCliente);
}
