package com.cryptoswap.exchange.infrastructure.db.actiontoken;

import com.cryptoswap.exchange.domain.exchange.ActionTokenRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.IssuedActionToken;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.RequiredArgsConstructor;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// A token's hash commits in a transaction of its own, before the email that carries the token is sent (#41).
@Component
@RequiredArgsConstructor
public class ActionTokenRepositoryAdapter implements ActionTokenRepository {

  private final ActionTokenJpaRepository tokens;

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void save(IssuedActionToken token) {
    var entity = new ActionTokenEntity();
    entity.setId(UuidCreator.getTimeOrderedEpoch());
    entity.setExchangeId(token.exchangeId());
    entity.setTokenHash(token.hash().value());
    entity.setPurpose(token.purpose().name());
    entity.setIssuedAt(token.issuedAt());
    tokens.save(entity);
  }

  @Override
  @Transactional(readOnly = true)
  public List<ActionSecretHash> hashesIssuedAfter(UUID exchangeId, Instant after) {
    return tokens.findHashesIssuedAfter(exchangeId, after).stream().map(ActionSecretHash::new).toList();
  }
}
