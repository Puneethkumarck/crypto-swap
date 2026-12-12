package com.cryptoswap.exchange.infrastructure.db.writeoff;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

interface WriteOffViewJpaRepository extends Repository<WriteOffViewEntity, UUID> {

  Page<WriteOffViewEntity> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);
}
