package com.cryptoswap.exchange.domain.notice;

import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import java.util.Optional;
import java.util.UUID;

// The reissues of Exchanges' action links (#43), one per Exchange and operator's Idempotency-Key.
public interface ActionLinkReissueRepository {

  // The reissue of the Exchange of this internal id with this key, if any.
  Optional<ActionLinkReissue> find(UUID exchangeId, String idempotencyKey);

  // Inserts a new order in the caller's transaction. Throws ConcurrentChangeException when its key is already taken.
  ActionLinkReissue order(ActionLinkReissue reissue);

  // Writes the outcome of an order on file, unless another settle wrote one first, and answers it as it is on file.
  ActionLinkReissue settle(ActionLinkReissue reissue);
}
