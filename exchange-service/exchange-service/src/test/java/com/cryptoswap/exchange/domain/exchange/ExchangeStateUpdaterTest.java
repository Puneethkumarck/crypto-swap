package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class ExchangeStateUpdaterTest {

  private final ExchangeStateUpdater updater = new ExchangeStateUpdater();

  @Test
  void shouldApplyEachStepToTheExchangeTheStepBeforeItLeft() {
    // given
    var created = createdExchange();
    var recorded = created.recordDeposit(seenDeposit(2), REQUIRED_CONFIRMATIONS, SOME_DEPOSIT_CLOCK);
    var confirmed = recorded.exchange().confirmDeposit(SOME_DEPOSIT_CLOCK);
    List<Function<Exchange, ExchangeChangeResult>> steps = List.of(
      exchange -> exchange.recordDeposit(seenDeposit(2), REQUIRED_CONFIRMATIONS, SOME_DEPOSIT_CLOCK),
      exchange -> exchange.confirmDeposit(SOME_DEPOSIT_CLOCK));

    // when
    var actual = updater.apply(created, steps);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(recorded, confirmed));
  }

  @Test
  void shouldChangeNothingWithoutSteps() {
    // when
    var actual = updater.apply(createdExchange(), List.of());

    // then
    assertThat(actual).isEmpty();
  }
}
