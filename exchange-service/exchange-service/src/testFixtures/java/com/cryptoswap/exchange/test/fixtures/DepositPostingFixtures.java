package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

// The fixtures' Exchange through the Posting of its confirmed deposit in the Ledger, five minutes after the deposit:
// requested, recorded, and failed. Each walks the real state machine, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class DepositPostingFixtures {

  public static final Instant SOME_POSTING_TIME = SOME_DEPOSIT_TIME.plus(Duration.ofMinutes(5));
  public static final Clock SOME_POSTING_CLOCK = Clock.fixed(SOME_POSTING_TIME, ZoneOffset.UTC);
  public static final Duration SOME_POSTING_TIMEOUT = Duration.ofMinutes(30);
  public static final String SOME_POSTING_REFERENCE = postingReference(SOME_EXCHANGE_ID);

  // The reference of an Exchange's deposit Posting request: the Exchange ID and the Stage that publishes it.
  public static String postingReference(UUID exchangeId) {
    return exchangeId + ":DEPOSIT_POSTING_TRIGGERED";
  }

  // The Posting request ledger-service receives for an Exchange's confirmed deposit: the amount at custody, owed to
  // the Guest.
  public static PostingRequestedEvent depositReceivedPosting(UUID exchangeId, String amount,
    com.cryptoswap.ledger.api.model.Asset asset) {
    return postingRequestedEventBuilder()
      .exchangeId(exchangeId)
      .reference(postingReference(exchangeId))
      .entries(List.of(debit(Account.CUSTODY, asset, amount), credit(Account.OWED_TO_GUESTS, asset, amount)))
      .build();
  }

  // The deposit-received Posting request for the fixtures' Exchange and its 0.5 BTC deposit.
  public static final PostingRequestedEvent SOME_DEPOSIT_RECEIVED_POSTING = depositReceivedPosting(SOME_EXCHANGE_ID,
    "0.5", com.cryptoswap.ledger.api.model.Asset.BTC);

  // Every change ledger-service's result makes to the Exchange at the fixtures' Posting time, as the handler applies
  // them.
  public static List<ExchangeChangeResult> posted(Exchange exchange, PostingOutcome outcome) {
    return new ExchangeStateUpdater().apply(exchange, exchange.postingSteps(outcome, SOME_POSTING_CLOCK));
  }

  // The fixtures' Exchange once its confirmed deposit's Posting is requested.
  public static Exchange postingExchange() {
    return confirmedExchange().requestPosting(SOME_POSTING_CLOCK).exchange();
  }

  // The fixtures' Exchange once ledger-service recorded its deposit.
  public static Exchange postedExchange() {
    return posted(postingExchange(), PostingOutcome.POSTED).getLast().exchange();
  }

  // The fixtures' Exchange once its Posting was refused or not answered in time.
  public static Exchange postingFailedExchange() {
    return postingExchange().failPosting(SOME_POSTING_CLOCK).exchange();
  }

  // An Exchange of its own, for tests that share a database, once its confirmed 0.5 BTC deposit's Posting is
  // requested.
  public static Exchange uniquePostingExchange() {
    var created = Exchange.createNew(uniqueNewExchange(), SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();
    var confirmed = depositSeen(created, seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast().exchange();
    return confirmed.requestPosting(SOME_POSTING_CLOCK).exchange();
  }

  // An Exchange of its own, for tests that share a database, once its confirmed 0.5 BTC deposit is recorded.
  public static Exchange uniquePostedExchange() {
    return posted(uniquePostingExchange(), PostingOutcome.POSTED).getLast().exchange();
  }
}
