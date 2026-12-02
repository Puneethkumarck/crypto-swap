package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_TIME;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.infrastructure.workflow.DepositSignal;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

// The 0.5 BTC deposit the fixtures' Exchange expects, as custody-service reports it an hour after creation,
// with the default confirmations each Asset needs (custody-service's, #18). Exchanges with a deposit are made by
// applying the deposit's steps through the ExchangeStateUpdater, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class DepositFixtures {

  public static final String SOME_TRANSFER_ID = "6a1f0d3c9b8e4f27a5c1d2e3f4a5b6c7";
  public static final String OTHER_TRANSFER_ID = "0b2e1c4d6f8a4e39b7d0c1e2f3a4b5c6";
  public static final String SOME_TRANSACTION_HASH = "9f2c4e6a8b0d1f3e5a7c9e1b3d5f7a9c0e2b4d6f8a0c2e4b6d8f0a2c4e6b8d0f";
  public static final Instant SOME_DEPOSIT_TIME = SOME_CREATION_TIME.plus(Duration.ofHours(1));
  public static final Clock SOME_DEPOSIT_CLOCK = Clock.fixed(SOME_DEPOSIT_TIME, ZoneOffset.UTC);
  // When custody-service reports the deposit dropped (#76), while it gains confirmations.
  public static final Instant SOME_DROP_TIME = SOME_DEPOSIT_TIME.plus(Duration.ofMinutes(30));
  public static final Clock SOME_DROP_CLOCK = Clock.fixed(SOME_DROP_TIME, ZoneOffset.UTC);
  // custody-service's defaults: a BTC deposit needs 2 confirmations, the others 12.
  public static final RequiredConfirmations REQUIRED_CONFIRMATIONS = new RequiredConfirmations(
    Map.of(Asset.BTC, 2, Asset.ETH, 12, Asset.USDT, 12, Asset.USDC, 12));

  // The fixtures' deposit with this many confirmations.
  public static SeenDeposit seenDeposit(int confirmations) {
    return new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), confirmations);
  }

  // The fixtures' deposit as the Exchange Workflow receives it, from this transfer with this many confirmations.
  public static DepositSignal depositSignal(String transferId, int confirmations) {
    return new DepositSignal(transferId, SOME_TRANSACTION_HASH, new BigDecimal("0.5"), Asset.BTC, confirmations);
  }

  // The fixtures' deposit as the Exchange Workflow receives it, with this many confirmations.
  public static DepositSignal depositSignal(int confirmations) {
    return depositSignal(SOME_TRANSFER_ID, confirmations);
  }

  // Every change a seen deposit makes to the Exchange at the fixtures' deposit time, as the handler applies them.
  public static List<ExchangeChangeResult> depositSeen(Exchange exchange, SeenDeposit seen,
    RequiredConfirmations required) {
    return new ExchangeStateUpdater().apply(exchange, exchange.depositSteps(seen, required, SOME_DEPOSIT_CLOCK));
  }

  // The fixtures' Exchange once its deposit was seen with 1 of 2 confirmations, in Confirming.
  public static Exchange confirmingExchange() {
    return depositSeen(createdExchange(), seenDeposit(1), REQUIRED_CONFIRMATIONS).getLast().exchange();
  }

  // The fixtures' Exchange once its deposit, with 1 of 2 confirmations, was dropped: Waiting again, with no deposit.
  public static Exchange droppedExchange() {
    var confirming = confirmingExchange();
    return new ExchangeStateUpdater().apply(confirming, confirming.dropSteps(SOME_TRANSFER_ID, SOME_DROP_CLOCK))
      .getLast().exchange();
  }

  // The fixtures' Exchange once its deposit has its 2 confirmations, still in Confirming.
  public static Exchange confirmedExchange() {
    return depositSeen(confirmingExchange(), seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast().exchange();
  }
}
