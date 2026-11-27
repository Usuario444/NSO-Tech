package com.ecommerce.repository.mongo;

import com.ecommerce.model.document.ClienteInfo;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ClienteInfoRepository extends MongoRepository<ClienteInfo, String> {
    Optional<ClienteInfo> findByIdCliente(Integer idCliente);
    void deleteByIdCliente(Integer idCliente);
}
