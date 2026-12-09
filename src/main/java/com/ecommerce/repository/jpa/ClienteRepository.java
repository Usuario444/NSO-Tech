package com.ecommerce.repository.jpa;

import com.ecommerce.model.entity.Cliente;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClienteRepository extends JpaRepository<Cliente, Integer> {
    Page<Cliente> findByNombreContainingIgnoreCaseOrEmailContainingIgnoreCase(
            String nombre, String email, Pageable pagina);

    @Query(value = """
            select c from Cliente c
            where c.idCliente = :idCliente
               or lower(c.nombre) like lower(concat('%', :texto, '%'))
               or lower(c.email) like lower(concat('%', :texto, '%'))
            order by case when c.idCliente = :idCliente then 0 else 1 end,
                     c.nombre asc, c.idCliente asc
            """,
            countQuery = """
            select count(c) from Cliente c
            where c.idCliente = :idCliente
               or lower(c.nombre) like lower(concat('%', :texto, '%'))
               or lower(c.email) like lower(concat('%', :texto, '%'))
            """)
    Page<Cliente> buscarPorTextoOId(@Param("texto") String texto,
                                    @Param("idCliente") Integer idCliente,
                                    Pageable pagina);
}
