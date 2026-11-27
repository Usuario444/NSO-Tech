package com.ecommerce.repository.jpa;

import com.ecommerce.model.entity.Cliente;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClienteRepository extends JpaRepository<Cliente, Integer> {
    List<Cliente> findAllByOrderByNombreAscIdClienteAsc();
    boolean existsByEmail(String email);
    boolean existsByEmailAndIdClienteNot(String email, Integer idCliente);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cliente c where c.idCliente = :idCliente")
    Optional<Cliente> buscarParaBloquear(@Param("idCliente") Integer idCliente);
}
