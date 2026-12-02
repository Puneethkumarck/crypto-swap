package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_TIME_IN_MICROS;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.creationpause.model.PausedCreation;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import lombok.NoArgsConstructor;

// Creation pauses walked through their real lifecycle: born paused by ops-alice, resumed by ops-bob.
@NoArgsConstructor(access = PRIVATE)
public final class CreationPauseFixtures {

  public static final Pair BTC_ETH = new Pair(Asset.BTC, Asset.ETH);
  public static final Pair ETH_BTC = new Pair(Asset.ETH, Asset.BTC);
  public static final CreationScope BTC_ETH_SCOPE = CreationScope.of(BTC_ETH);
  public static final CreationScope ETH_BTC_SCOPE = CreationScope.of(ETH_BTC);
  public static final String RESUME_REASON = "Venue back";

  // The scope as ops-alice paused it, for SOME_REASON at SOME_ACTION_CLOCK's time.
  public static CreationPause pausedCreation(CreationScope scope) {
    return CreationPause.createNew(scope, ALICE_USER, SOME_REASON, SOME_ACTION_CLOCK).creationPause();
  }

  // The scope as the list of what is paused reads pausedCreation(scope).
  public static PausedCreation pausedScope(CreationScope scope) {
    return new PausedCreation(scope, ALICE_USER, SOME_REASON, SOME_ACTION_TIME_IN_MICROS);
  }

  // The scope paused by ops-alice, then resumed by ops-bob for RESUME_REASON.
  public static CreationPause resumedCreation(CreationScope scope) {
    return pausedCreation(scope).resume(BOB_USER, RESUME_REASON, SOME_ACTION_CLOCK).creationPause();
  }
}
