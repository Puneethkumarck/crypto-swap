package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIME;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screened;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.uniqueScreeningExchange;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.WatchDepositCommand;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

// The fixtures' Exchange through the sweep of its clear 0.5 BTC deposit to the Venue, five minutes after its
// screening: the sweep, the Venue's credit and the sweep's Posting, each requested, completed and failed. Each walks
// the real state machine, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class SweepFixtures {

  public static final Instant SOME_SWEEP_TIME = SOME_SCREENING_TIME.plus(Duration.ofMinutes(5));
  public static final Clock SOME_SWEEP_CLOCK = Clock.fixed(SOME_SWEEP_TIME, ZoneOffset.UTC);
  public static final Duration SOME_SWEEP_TIMEOUT = Duration.ofHours(2);
  public static final Duration SOME_VENUE_CREDIT_TIMEOUT = Duration.ofHours(2);
  // The Venue's funding address for BTC.
  public static final String SOME_FUNDING_ADDRESS = "bc1qm34lsc65zpw79lxes69zkqmk6ee3ewf0j77s3h";
  public static final String SOME_SWEEP_HASH = "4a5e1e4baab89f3a32518a88c31bc87f618f76673e2cc77ab2127b7afdeda33b";
  public static final CryptoAmount SOME_SWEPT_AMOUNT = new CryptoAmount(new BigDecimal("0.5"), Asset.BTC);
  public static final CryptoAmount SOME_SWEEP_FEE = new CryptoAmount(new BigDecimal("0.0001"), Asset.BTC);
  public static final String SOME_SWEEP_REFERENCE = sweepReference(SOME_EXCHANGE_ID);
  public static final String SOME_VENUE_CREDIT_REFERENCE = venueCreditReference(SOME_EXCHANGE_ID);
  public static final String SOME_SWEEP_POSTING_REFERENCE = sweepPostingReference(SOME_EXCHANGE_ID);
  // custody-service's results for the fixtures' sweep: confirmed with its hash and fee, or failed with nothing sent.
  public static final TransferResult COMPLETED_SWEEP = new TransferResult(TransferOutcome.COMPLETED, SOME_SWEEP_HASH,
    SOME_SWEEP_FEE);
  public static final TransferResult FAILED_SWEEP = new TransferResult(TransferOutcome.FAILED, null, null);

  // The reference of an Exchange's sweep request: the Exchange ID and the Stage that publishes it.
  public static String sweepReference(UUID exchangeId) {
    return exchangeId + ":SWEEP_TRIGGERED";
  }

  // The reference of an Exchange's request to watch for the Venue's credit.
  public static String venueCreditReference(UUID exchangeId) {
    return exchangeId + ":VENUE_CREDIT_TRIGGERED";
  }

  // The reference of an Exchange's sweep Posting request.
  public static String sweepPostingReference(UUID exchangeId) {
    return exchangeId + ":SWEEP_POSTING_TRIGGERED";
  }

  // The transfer request custody-service receives to sweep an Exchange's deposit to the funding address.
  public static RequestTransferCommand sweepRequest(UUID exchangeId, AssetCode asset, String amount,
    String fundingAddress) {
    return requestTransferCommandBuilder()
      .idempotencyReference(sweepReference(exchangeId))
      .purpose(TransferPurpose.SWEEP_TO_VENUE)
      .exchangeId(exchangeId)
      .asset(asset)
      .amount(new BigDecimal(amount))
      .destinationAddress(fundingAddress)
      .build();
  }

  // The watch request venue-service receives for an Exchange's sweep transaction.
  public static WatchDepositCommand watchRequest(UUID exchangeId, com.cryptoswap.venue.api.model.Asset asset,
    String transactionHash) {
    return new WatchDepositCommand(exchangeId, venueCreditReference(exchangeId), asset, transactionHash);
  }

  // The Posting request ledger-service receives for an Exchange's credited sweep: the amount moved from custody to
  // the Venue, and the network fee custody paid, each in its own Asset.
  public static PostingRequestedEvent sweepPosting(UUID exchangeId, com.cryptoswap.ledger.api.model.Asset asset,
    String amount, com.cryptoswap.ledger.api.model.Asset feeAsset, String fee) {
    return postingRequestedEventBuilder()
      .exchangeId(exchangeId)
      .reference(sweepPostingReference(exchangeId))
      .description("Sweep to the Venue")
      .entries(List.of(debit(Account.VENUE, asset, amount), credit(Account.CUSTODY, asset, amount),
        debit(Account.NETWORK_FEES, feeAsset, fee), credit(Account.CUSTODY, feeAsset, fee)))
      .build();
  }

  // Every change entering the sweep makes to the Exchange at the fixtures' sweep time, as the handler applies them.
  // An Exchange of its own in Exchanging once its sweep is requested, for tests that write it.
  public static Exchange uniqueSweepingExchange() {
    return sweepEntered(screened(uniqueScreeningExchange(), ScreeningDecision.PROCEED).getLast().exchange()).getLast()
      .exchange();
  }

  public static List<ExchangeChangeResult> sweepEntered(Exchange exchange) {
    return new ExchangeStateUpdater().apply(exchange, exchange.sweepSteps(SOME_FUNDING_ADDRESS, SOME_SWEEP_CLOCK));
  }

  // Every change custody-service's result makes to the Exchange at the fixtures' sweep time.
  public static List<ExchangeChangeResult> swept(Exchange exchange, TransferResult result) {
    return new ExchangeStateUpdater().apply(exchange, exchange.sweepResultSteps(result, SOME_SWEEP_CLOCK));
  }

  // The fixtures' Exchange once its sweep is requested, in Exchanging.
  public static Exchange sweepingExchange() {
    return sweepEntered(screenedExchange()).getLast().exchange();
  }

  // The fixtures' Exchange once custody-service reported its sweep confirmed.
  public static Exchange sweptExchange() {
    return swept(sweepingExchange(), COMPLETED_SWEEP).getLast().exchange();
  }

  // The fixtures' Exchange once no sweep result came in time.
  public static Exchange sweepTimedOutExchange() {
    return sweepingExchange().failSweep(SOME_SWEEP_CLOCK).exchange();
  }

  // The fixtures' Exchange stopped for an operator because its sweep could not be requested: the funding address
  // could not be read.
  public static Exchange sweepUnrequestedExchange() {
    return screenedExchange().failSweepRequest(SOME_SWEEP_CLOCK).exchange();
  }

  // The fixtures' Exchange once custody-service reported its sweep failed.
  public static Exchange sweepRefusedExchange() {
    return swept(sweepingExchange(), FAILED_SWEEP).getLast().exchange();
  }

  // The fixtures' Exchange once venue-service is asked for the Venue's credit.
  public static Exchange creditingExchange() {
    return sweptExchange().requestVenueCredit(SOME_SWEEP_CLOCK).exchange();
  }

  // The fixtures' Exchange once no credit was reported in time.
  public static Exchange creditFailedExchange() {
    return creditingExchange().failVenueCredit(SOME_SWEEP_CLOCK).exchange();
  }

  // The fixtures' Exchange once the Venue's credit was reported.
  public static Exchange creditedExchange() {
    return new ExchangeStateUpdater().apply(creditingExchange(), creditingExchange().venueCreditSteps(
      SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  // The fixtures' Exchange once its sweep's Posting is requested.
  public static Exchange sweepPostingExchange() {
    return creditedExchange().requestSweepPosting(SOME_SWEEP_CLOCK).exchange();
  }

  // The fixtures' Exchange once ledger-service recorded its sweep.
  public static Exchange sweepPostedExchange() {
    return new ExchangeStateUpdater().apply(sweepPostingExchange(), sweepPostingExchange().sweepPostingSteps(
      PostingOutcome.POSTED, SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  // The fixtures' Exchange once its sweep's Posting was refused or not answered in time.
  public static Exchange sweepPostingFailedExchange() {
    return sweepPostingExchange().failSweepPosting(SOME_SWEEP_CLOCK).exchange();
  }
}
