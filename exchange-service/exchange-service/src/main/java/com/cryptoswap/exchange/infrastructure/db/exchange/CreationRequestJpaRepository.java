package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.Channel;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface CreationRequestJpaRepository extends JpaRepository<CreationRequestEntity, UUID> {

  Optional<CreationRequestEntity> findByChannelAndIdempotencyKey(Channel channel, UUID idempotencyKey);
}
