package com.cryptoswap.exchange.domain.creationpause;

import com.cryptoswap.exchange.domain.creationpause.model.CreationPausePage;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.creationpause.model.query.ListCreationPausesQuery;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CreationPauseQueryHandler {

  private final CreationPauseRepository pauses;

  @Transactional(readOnly = true)
  public boolean isPaused(Pair pair) {
    return pauses.findByScopes(CreationScope.covering(pair)).stream().anyMatch(CreationPause::isPaused);
  }

  @Transactional(readOnly = true)
  public CreationPausePage listPaused(ListCreationPausesQuery query) {
    return pauses.findPaused(query);
  }
}
