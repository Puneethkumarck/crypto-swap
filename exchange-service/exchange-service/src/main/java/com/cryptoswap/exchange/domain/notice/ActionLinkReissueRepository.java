package com.cryptoswap.exchange.domain.notice;

import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import java.util.Optional;
import java.util.UUID;

public interface ActionLinkReissueRepository {

  Optional<ActionLinkReissue> find(UUID exchangeId, String idempotencyKey);

  ActionLinkReissue order(ActionLinkReissue reissue);

  ActionLinkReissue settle(ActionLinkReissue reissue);
}
