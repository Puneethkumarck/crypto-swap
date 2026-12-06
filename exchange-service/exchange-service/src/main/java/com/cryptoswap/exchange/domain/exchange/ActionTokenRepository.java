package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.IssuedActionToken;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

// The hashes of the action tokens made for Exchanges (ADR-0009, #41).
public interface ActionTokenRepository {

  // Commits the token's hash in a transaction of its own, so the link that carries it works before it is sent.
  void save(IssuedActionToken token);

  // The hashes of the tokens made for the Exchange of this internal id and issued after the instant, none when it has
  // none.
  List<ActionSecretHash> hashesIssuedAfter(UUID exchangeId, Instant after);
}
