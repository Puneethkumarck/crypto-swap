package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.Side;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

// The fixtures' Exchange through the screening of its confirmed deposit, ten minutes after the deposit: requested,
// decided, timed out and held. Each walks the real state machine, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class ScreeningFixtures {

  public static final Instant SOME_SCREENING_TIME = SOME_DEPOSIT_TIME.plus(Duration.ofMinutes(10));
  public static final Clock SOME_SCREENING_CLOCK = Clock.fixed(SOME_SCREENING_TIME, ZoneOffset.UTC);
  public static final Duration SOME_SCREENING_TIMEOUT = Duration.ofMinutes(30);
  public static final String SOME_SCREENING_REFERENCE = SOME_EXCHANGE_ID + ":DEPOSIT_SCREENING_TRIGGERED";
  public static final String SOME_POSTING_REFERENCE = SOME_EXCHANGE_ID + ":DEPOSIT_CONFIRMED";

  // The deposit screening request compliance-service receives for an Exchange's confirmed deposit.
  public static DepositScreeningRequest depositScreeningRequest(UUID exchangeId, String depositAddress,
    String transactionHash, String amount, com.cryptoswap.compliance.api.model.Asset asset) {
    return DepositScreeningRequest.builder()
      .exchangeId(exchangeId)
      .reference(exchangeId + ":DEPOSIT_SCREENING_TRIGGERED")
      .asset(asset)
      .depositAddress(depositAddress)
      .transactionHash(transactionHash)
      .amount(new BigDecimal(amount))
      .build();
  }

  // The deposit screening request for the fixtures' Exchange and its 0.5 BTC deposit.
  public static final DepositScreeningRequest SOME_DEPOSIT_SCREENING_REQUEST = depositScreeningRequest(
    SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, SOME_TRANSACTION_HASH, "0.5",
    com.cryptoswap.compliance.api.model.Asset.BTC);

  // The Posting request ledger-service receives when an Exchange's deposit is confirmed: the amount at custody,
  // owed to the Guest.
  public static PostingRequestedEvent depositReceivedPosting(UUID exchangeId, String amount,
    com.cryptoswap.ledger.api.model.Asset asset) {
    return PostingRequestedEvent.builder()
      .exchangeId(exchangeId)
      .reference(exchangeId + ":DEPOSIT_CONFIRMED")
      .description("Deposit received")
      .entries(List.of(new PostingEntry(Account.CUSTODY, Side.DEBIT, asset, new BigDecimal(amount)),
        new PostingEntry(Account.OWED_TO_GUESTS, Side.CREDIT, asset, new BigDecimal(amount))))
      .build();
  }

  // The deposit-received Posting request for the fixtures' Exchange and its 0.5 BTC deposit.
  public static final PostingRequestedEvent SOME_DEPOSIT_RECEIVED_POSTING = depositReceivedPosting(SOME_EXCHANGE_ID,
    "0.5", com.cryptoswap.ledger.api.model.Asset.BTC);

  // Every change a decision makes to the Exchange at the fixtures' screening time, as the handler applies them.
  public static List<ExchangeChangeResult> screened(Exchange exchange, ScreeningDecision decision) {
    return new ExchangeStateUpdater().apply(exchange, exchange.screeningSteps(decision, SOME_SCREENING_CLOCK));
  }

  // The fixtures' Exchange once its confirmed deposit's screening is requested.
  public static Exchange screeningExchange() {
    return confirmedExchange().requestScreening(SOME_SCREENING_CLOCK).exchange();
  }

  // An Exchange of its own, for tests that share a database, once its confirmed 0.5 BTC deposit's screening is
  // requested.
  public static Exchange uniqueScreeningExchange() {
    var created = Exchange.createNew(uniqueNewExchange(), SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();
    var confirmed = depositSeen(created, seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast().exchange();
    return confirmed.requestScreening(SOME_SCREENING_CLOCK).exchange();
  }

  // The fixtures' Exchange once no screening decision came in time.
  public static Exchange screeningFailedExchange() {
    return screeningExchange().failScreening(SOME_SCREENING_CLOCK).exchange();
  }

  // The fixtures' Exchange once screening decided proceed.
  public static Exchange screenedExchange() {
    return screened(screeningExchange(), ScreeningDecision.PROCEED).getLast().exchange();
  }

  // The fixtures' Exchange once screening held its deposit, in Verifying.
  public static Exchange heldExchange() {
    return screened(screeningExchange(), ScreeningDecision.HOLD).getLast().exchange();
  }
}
