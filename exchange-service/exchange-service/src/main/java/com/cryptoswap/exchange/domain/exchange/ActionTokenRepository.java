package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.IssuedActionToken;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ActionTokenRepository {

  void save(IssuedActionToken token);

  List<ActionSecretHash> hashesIssuedAfter(UUID exchangeId, Instant after);
}
