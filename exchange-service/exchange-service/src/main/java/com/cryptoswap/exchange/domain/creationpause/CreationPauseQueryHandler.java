package com.cryptoswap.exchange.domain.creationpause;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import lombok.RequiredArgsConstructor;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Reads what is paused; changes nothing.
@Service
@RequiredArgsConstructor
public class CreationPauseQueryHandler {

  private final CreationPauseRepository pauses;

  // Whether a creation of the pair is refused: all pairs or the pair itself are paused.
  @Transactional(readOnly = true)
  public boolean isPaused(Pair pair) {
    return pauses.findByScopes(CreationScope.covering(pair)).stream().anyMatch(CreationPause::isPaused);
  }

  // Every scope paused now, all pairs first and then the pairs in a fixed order.
  @Transactional(readOnly = true)
  public List<CreationPause> listPaused() {
    return pauses.findPaused().stream()
      .sorted(Comparator.comparing(CreationPause::scope, CreationScope.ORDER))
      .toList();
  }
}
