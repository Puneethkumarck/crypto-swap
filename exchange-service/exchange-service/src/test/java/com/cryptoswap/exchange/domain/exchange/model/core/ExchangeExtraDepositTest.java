package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_ADDRESS_COOLDOWN;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_START_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.addressKeptExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.expiredCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.refundedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.firstSeenBy;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.sameAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payingOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostedExchange;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositReturnRequested;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class ExchangeExtraDepositTest {

  private static final String CLOSE_KEY = "6e2d1f3a-4b5c-4d6e-9f7a-8b9c0d1e2f3a";

  private static List<ExchangeChangeResult> run(Exchange exchange,
    List<Function<Exchange, ExchangeChangeResult>> steps) {
    return new ExchangeStateUpdater().apply(exchange, steps);
  }

  private static Exchange last(Exchange exchange, List<Function<Exchange, ExchangeChangeResult>> steps) {
    return run(exchange, steps).getLast().exchange();
  }

  private static Exchange withPostedRecord(Exchange exchange) {
    var opened = last(exchange, exchange.depositSteps(wrongAssetSeen(12), REQUIRED_CONFIRMATIONS,
      EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));
    var triggered = last(opened, opened.extraDepositDueSteps(EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ,
      SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));
    var reference = triggered.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    return last(triggered,
      triggered.extraDepositPostedSteps(EXTRA_TRANSFER_ID, reference, PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN,
        SOME_DEPOSIT_CLOCK));
  }

  private static ExtraDepositOrder closeOrder() {
    return new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE, CLOSE_KEY, null, "Returned by hand", "ops-alice", null,
      SOME_DEPOSIT_TIME, false);
  }

  private static Exchange closed(Exchange exchange, Clock clock) {
    var depositId = exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
    var ordered = exchange.orderExtraDeposit(depositId, closeOrder()).exchange();
    return last(ordered,
      ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ, SOME_ADDRESS_COOLDOWN, clock));
  }

  @Nested
  class WhenAnotherTransferArrivesWhileTheDepositConfirms {

    @Test
    void shouldRaiseACandidatesConfirmations() {
      // given
      var withCandidate = last(confirmingExchange(), confirmingExchange().depositSteps(sameAssetSeen(1),
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // when
      var actual = last(withCandidate, withCandidate.depositSteps(sameAssetSeen(3), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.depositCandidates()).isEqualTo(List.of(sameAssetSeen(3)));
      assertThat(withCandidate.depositSteps(sameAssetSeen(1), REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        SOME_DEPOSIT_CLOCK)).isEmpty();
    }

    @Test
    void shouldOpenARecordForEachCandidateWhenTheDepositConfirms() {
      // given
      var withCandidate = confirmingExchange().toBuilder().depositCandidates(List.of(sameAssetSeen(1))).build();

      // when
      var actual = run(withCandidate, withCandidate.depositSteps(seenDeposit(2), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // then
      var confirmed = actual.getLast().exchange();
      assertThat(confirmed.depositCandidates()).isEmpty();
      assertThat(confirmed.extraDeposits()).isEqualTo(List.of(firstSeenBy(withCandidate, sameAssetSeen(1))));
      assertThat(confirmed.status()).isEqualTo(Exchange.Status.VERIFYING);
      assertThat(confirmed.ownStatus()).isNotEqualTo(Exchange.Status.VERIFYING);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .contains(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID),
          new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.VERIFYING, SOME_DEPOSIT_TIME));
    }

    @Test
    void shouldTakeACandidateAsTheDepositAfterADrop() {
      // given
      var withCandidate = confirmingExchange().toBuilder().depositCandidates(List.of(sameAssetSeen(1))).build();
      var waiting = last(withCandidate, withCandidate.dropSteps(SOME_TRANSFER_ID, SOME_DEPOSIT_CLOCK));

      // when
      var actual = last(waiting, waiting.depositSteps(sameAssetSeen(1), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.depositCandidates()).isEmpty();
      assertThat(Objects.requireNonNull(actual.deposit()).transferId()).isEqualTo(EXTRA_TRANSFER_ID);
      assertThat(actual.extraDeposits()).isEmpty();
    }

    @Test
    void shouldForgetACandidateThatDrops() {
      // given
      var withCandidate = confirmingExchange().toBuilder().depositCandidates(List.of(sameAssetSeen(1))).build();

      // when
      var actual = last(withCandidate, withCandidate.dropSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual).isEqualTo(withCandidate.toBuilder().depositCandidates(List.of()).build());
    }
  }

  @Nested
  class Overlay {

    @Test
    void shouldReadVerifyingWithTheIrregularReasonWhileARecordIsOpen() {
      // when
      var actual = withPostedRecord(createdExchange());

      // then
      assertThat(actual.status()).isEqualTo(Exchange.Status.VERIFYING);
      assertThat(actual.ownStatus()).isEqualTo(Exchange.Status.WAITING);
      assertThat(actual.verifyingReason()).isEqualTo(VerifyingReason.IRREGULAR_DEPOSIT);
      assertThat(actual.openExtraDeposits()).isEqualTo(1);
    }

    @Test
    void shouldPublishTheOwnStatusAgainWhenTheLastRecordCloses() {
      // given
      var open = withPostedRecord(createdExchange());
      var depositId = open.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var ordered = open.orderExtraDeposit(depositId, closeOrder()).exchange();

      // when
      var actual = run(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ,
        SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .isEqualTo(List.of(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.WAITING, SOME_DEPOSIT_TIME)));
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.WAITING);
      assertThat(actual.getLast().exchange().verifyingReason()).isNull();
    }

    @Test
    void shouldNotReadVerifyingForADepositBelowTheMinimum() {
      // given
      var small = new SeenDeposit(EXTRA_TRANSFER_ID, "0xsmall", cryptoAmount("0.001", Asset.ETH), 0);

      // when
      var actual = run(createdExchange(), createdExchange().depositSteps(small, REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .isEqualTo(List.of(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID)));
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.WAITING);
    }

    @Test
    void shouldSignalTheRecordOnAnOrderAndNotOnARepeat() {
      // given
      var open = withPostedRecord(createdExchange());
      var depositId = open.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var ordered = open.orderExtraDeposit(depositId, closeOrder());

      // when
      var actual = ordered.exchange().orderExtraDeposit(depositId, closeOrder());

      // then
      assertThat(ordered.event()).isEqualTo(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
      assertThat(actual).isEqualTo(new ExchangeChangeResult(ordered.exchange(), null));
    }
  }

  @Nested
  class AddressHoldAndRelease {

    @Test
    void shouldHoldTheAddressForAnOpenRecordAtTheCooldownsEnd() {
      // given
      var cooling = withPostedRecord(finishedCoolingExchange());

      // when
      var actual = cooling.releaseAddress(SOME_COOLDOWN_END_CLOCK);

      // then
      var cooldown = Objects.requireNonNull(actual.exchange().depositAddressCooldown());
      assertThat(actual.event()).isNull();
      assertThat(cooldown.heldBy()).isEqualTo(EXTRA_TRANSFER_ID);
      assertThat(cooldown.isReleased()).isFalse();
    }

    @Test
    void shouldReleaseTheHeldAddressWhenTheLastRecordClosesAfterTheCooldown() {
      // given
      var held = withPostedRecord(finishedCoolingExchange()).releaseAddress(SOME_COOLDOWN_END_CLOCK).exchange();
      var depositId = held.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var ordered = held.orderExtraDeposit(depositId, closeOrder()).exchange();

      // when
      var actual = run(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_END_CLOCK));

      // then
      var cooldown = Objects.requireNonNull(actual.getLast().exchange().depositAddressCooldown());
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .contains(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
      assertThat(cooldown.releasedAt()).isEqualTo(SOME_COOLDOWN_END);
    }

    @Test
    void shouldKeepTheHeldAddressWhileAnotherRecordIsStillOpen() {
      // given
      var held = withPostedRecord(finishedCoolingExchange()).releaseAddress(SOME_COOLDOWN_END_CLOCK).exchange();
      var other = new SeenDeposit("transfer-still-open", EXTRA_TRANSACTION_HASH, cryptoAmount("0.5", Asset.ETH), 0);
      var twoOpen = last(held, held.depositSteps(other, REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        SOME_COOLDOWN_END_CLOCK));
      var depositId = twoOpen.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var ordered = twoOpen.orderExtraDeposit(depositId, closeOrder()).exchange();

      // when
      var actual = run(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_END_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .doesNotContain(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
      assertThat(Objects.requireNonNull(actual.getLast().exchange().depositAddressCooldown()).isReleased()).isFalse();
      assertThat(actual.getLast().exchange().openExtraDeposits()).isEqualTo(1);
    }

    @Test
    void shouldKeepTheAddressWhenARecordClosesBeforeTheCooldownEnds() {
      // when
      var actual = closed(withPostedRecord(finishedCoolingExchange()), SOME_DEPOSIT_CLOCK);

      // then
      assertThat(Objects.requireNonNull(actual.depositAddressCooldown()).isReleased()).isFalse();
      assertThat(actual.canReleaseHeldAddress(SOME_COOLDOWN_END)).isFalse();
    }

    @Test
    void shouldNeverReleaseAnAddressHeldForATransferWithNoRecord() {
      // when
      var actual = addressKeptExchange().canReleaseHeldAddress(SOME_COOLDOWN_END);

      // then
      assertThat(actual).isFalse();
    }
  }

  @Nested
  class CooldownDeposits {

    private static final CryptoAmount BTC_FEE = cryptoAmount("0.0001", Asset.BTC);
    private static final String REFUND_HASH = "8b0d2f4a6c8e0b2d4f6a8c0e2b4d6f8a0c2e4b6d8f0a2c4e6b8d0f1a3c5e7f9b";
    private static final Clock DAY_THREE = Clock.offset(SOME_COOLDOWN_START_CLOCK, Duration.ofDays(3));

    private static Exchange opened(Exchange exchange) {
      return last(exchange, exchange.depositSteps(sameAssetSeen(12), REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        SOME_COOLDOWN_START_CLOCK));
    }

    private static Exchange due(Exchange exchange, RefundFeeQuote fee, Clock clock) {
      return last(exchange, exchange.extraDepositDueSteps(EXTRA_TRANSFER_ID, fee, SOME_ADDRESS_COOLDOWN, clock));
    }

    private static String awaited(Exchange exchange) {
      return exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    }

    private static Exchange posted(Exchange exchange) {
      var triggered = due(opened(exchange), RefundFeeQuote.NOT_READ, SOME_COOLDOWN_START_CLOCK);
      return last(triggered, triggered.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));
    }

    private static Exchange screening(Exchange exchange) {
      return due(posted(exchange), RefundFeeQuote.NOT_READ, SOME_COOLDOWN_START_CLOCK);
    }

    private static Exchange screened(Exchange exchange, ScreeningDecision decision) {
      var asked = screening(exchange);
      return last(asked, asked.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, awaited(asked), decision,
        SOME_COOLDOWN_START_CLOCK));
    }

    private static Exchange refundTriggered(Exchange exchange) {
      return due(screened(exchange, ScreeningDecision.PROCEED), RefundFeeQuote.of(BTC_FEE), SOME_COOLDOWN_START_CLOCK);
    }

    private static Exchange refundPosted(Exchange exchange, Clock clock) {
      var triggered = refundTriggered(exchange);
      var sent = last(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        new TransferResult(TransferOutcome.COMPLETED, REFUND_HASH, null), clock));
      return last(sent, sent.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(sent), PostingOutcome.POSTED,
        SOME_ADDRESS_COOLDOWN, clock));
    }

    private static ExtraDeposit record(Exchange exchange) {
      return exchange.requireExtraDeposit(EXTRA_TRANSFER_ID);
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.exchange.model.core.ExchangeExtraDepositTest#doneExchanges")
    void shouldOpenACooldownRecordWithTheOwnStatusUnchanged(Exchange done) {
      // when
      var actual = opened(done);

      // then
      assertThat(record(actual).kind()).isEqualTo(ExtraDeposit.Kind.COOLDOWN);
      assertThat(actual.status()).isEqualTo(done.ownStatus());
      assertThat(actual.verifyingReason()).isNull();
      assertThat(actual.openExtraDeposits()).isZero();
      assertThat(record(actual).keepsTheAddress()).isTrue();
    }

    @Test
    void shouldOpenAnIrregularRecordForAnotherAssetDuringTheCooldown() {
      // when
      var actual = last(finishedCoolingExchange(), finishedCoolingExchange().depositSteps(wrongAssetSeen(0),
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(record(actual).kind()).isEqualTo(ExtraDeposit.Kind.IRREGULAR);
      assertThat(actual.status()).isEqualTo(Exchange.Status.VERIFYING);
    }

    @Test
    void shouldKeepARecordIrregularWhenTheExchangeFinishesAfterIt() {
      // given
      var sending = last(payingOutExchange(), payingOutExchange().depositSteps(sameAssetSeen(0),
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));

      // when
      var actual = sending.requireExtraDeposit(EXTRA_TRANSFER_ID).kind();

      // then
      assertThat(actual).isEqualTo(ExtraDeposit.Kind.IRREGULAR);
    }

    @Test
    void shouldTakeADepositInsideTheLateWindowAsTheExchangesOwn() {
      // when
      var actual = expiredExchange().fitOf(sameAssetSeen(0));

      // then
      assertThat(actual).isEqualTo(DepositFit.FITS);
    }

    @Test
    void shouldRequestTheScreeningOnceThePostingIsRecorded() {
      // given
      var posted = posted(finishedCoolingExchange());

      // when
      var actual = run(posted, posted.extraDepositDueSteps(EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      var prefix = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID);
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.SCREENING_TRIGGERED);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new DepositScreeningRequested(SOME_EXCHANGE_ID, prefix + ":SCREENING:1",
          posted.depositAddress(), EXTRA_TRANSACTION_HASH, sameAssetSeen(12).amount()));
      assertThat(actual.getLast().exchange().extraDepositStep(EXTRA_TRANSFER_ID,
        new PostingTimeout(Duration.ofMinutes(5)), new RefundTimeout(Duration.ofHours(2)),
        new ScreeningTimeout(Duration.ofMinutes(30))))
        .isEqualTo(ExtraDepositStep.waitingFor(new ResultWait(prefix + ":SCREENING:1", Duration.ofMinutes(30))));
    }

    @Test
    void shouldRefundTheDepositLessTheFeeToTheRefundAddressOnceScreened() {
      // given
      var screened = screened(finishedCoolingExchange(), ScreeningDecision.PROCEED);

      // when
      var actual = run(screened, screened.extraDepositDueSteps(EXTRA_TRANSFER_ID, RefundFeeQuote.of(BTC_FEE),
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      var refund = Objects.requireNonNull(record(actual.getLast().exchange()).depositReturn());
      assertThat(refund.destinationAddress()).isEqualTo(SOME_REFUND_ADDRESS);
      assertThat(refund.amount()).isEqualTo(cryptoAmount("0.2999", Asset.BTC));
      assertThat(refund.withheld()).isEqualTo(BTC_FEE);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new ExtraDepositReturnRequested(SOME_EXCHANGE_ID, awaited(actual.getLast().exchange()),
          EXTRA_TRANSFER_ID, screened.depositAddress(), SOME_REFUND_ADDRESS, cryptoAmount("0.2999", Asset.BTC)));
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.FINISHED);
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
    void shouldStopAHeldOrRefusedDepositKeepingTheAddress(ScreeningDecision decision) {
      // when
      var actual = screened(finishedCoolingExchange(), decision);

      // then
      assertThat(record(actual).getCurrentState()).isEqualTo(ExtraDeposit.Status.SCREENING_HELD);
      assertThat(record(actual).keepsTheAddress()).isTrue();
      assertThat(actual.status()).isEqualTo(Exchange.Status.VERIFYING);
      assertThat(actual.ownStatus()).isEqualTo(Exchange.Status.FINISHED);
      assertThat(actual.verifyingReason()).isEqualTo(VerifyingReason.DEPOSIT_REVIEW);
      assertThat(actual.openExtraDeposits()).isZero();
      assertThat(actual.overlaidExtraDeposits()).isEqualTo(1);
      assertThat(record(actual).isReturnable()).isFalse();
    }

    @Test
    void shouldPublishVerifyingWhenAHoldPutsTheDepositUnderReview() {
      // given
      var asked = screening(finishedCoolingExchange());

      // when
      var actual = run(asked, asked.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, awaited(asked), ScreeningDecision.HOLD,
        SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.VERIFYING,
          SOME_COOLDOWN_START_CLOCK.instant()));
    }

    private static CooldownReviewAction review(CooldownReviewAction.Kind kind, String reference, boolean rescreened) {
      return new CooldownReviewAction(kind, "8a4f3b5c-6d7e-4f8a-9b0c-1d2e3f4a5b6c", "Checked by compliance",
        "ops-alice", reference, rescreened, null, SOME_COOLDOWN_START_CLOCK.instant());
    }

    @Test
    void shouldSignalTheWorkflowOnAReviewAndStayUnderReview() {
      // given
      var held = screened(finishedCoolingExchange(), ScreeningDecision.HOLD);
      var reference = record(held).latestScreeningReference().orElseThrow();

      // when
      var actual = run(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        review(CooldownReviewAction.Kind.REFUND, reference, false), SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .containsExactly(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
      assertThat(record(actual.getLast().exchange()).getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_DECIDED);
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.VERIFYING);
    }

    @Test
    void shouldReadTheOwnStatusAgainOnceAReviewedRefundIsPosted() {
      // given
      var held = screened(finishedCoolingExchange(), ScreeningDecision.HOLD);
      var decided = last(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        review(CooldownReviewAction.Kind.REFUND, record(held).latestScreeningReference().orElseThrow(), false),
        SOME_COOLDOWN_START_CLOCK));
      var triggered = due(decided, RefundFeeQuote.of(BTC_FEE), SOME_COOLDOWN_START_CLOCK);
      var sent = last(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        new TransferResult(TransferOutcome.COMPLETED, REFUND_HASH, null), SOME_COOLDOWN_START_CLOCK));

      // when
      var actual = run(sent, sent.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(sent), PostingOutcome.POSTED,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(Objects.requireNonNull(record(triggered).depositReturn()).destinationAddress())
        .isEqualTo(SOME_REFUND_ADDRESS);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .contains(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FINISHED,
          SOME_COOLDOWN_START_CLOCK.instant()));
      assertThat(actual.getLast().exchange().status()).isEqualTo(Exchange.Status.FINISHED);
      assertThat(actual.getLast().exchange().verifyingReason()).isNull();
    }

    @Test
    void shouldKeepAKeptDepositUnderReview() {
      // given
      var held = screened(finishedCoolingExchange(), ScreeningDecision.REFUSE);

      // when
      var actual = last(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        review(CooldownReviewAction.Kind.KEEP, record(held).latestScreeningReference().orElseThrow(), false),
        SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(actual.status()).isEqualTo(Exchange.Status.VERIFYING);
      assertThat(actual.verifyingReason()).isEqualTo(VerifyingReason.DEPOSIT_REVIEW);
      assertThat(actual.extraDepositDueSteps(EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ, SOME_ADDRESS_COOLDOWN,
        SOME_COOLDOWN_START_CLOCK)).isEmpty();
    }

    @Test
    void shouldStopWithoutARefundAddressOnFile() {
      // given
      var screened = screened(finishedCoolingExchange(), ScreeningDecision.PROCEED).toBuilder().refundAddress(null)
        .build();

      // when
      var actual = run(screened, screened.extraDepositDueSteps(EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.REFUND_ADDRESS_MISSING);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList()).isEmpty();
      assertThat(record(actual.getLast().exchange()).isReturnable()).isTrue();
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.exchange.model.core.ExchangeExtraDepositTest#unusableFees")
    void shouldStopWhenNoFeeBelowTheAmountIsKnown(RefundFeeQuote fee) {
      // given
      var screened = screened(finishedCoolingExchange(), ScreeningDecision.PROCEED);

      // when
      var actual = run(screened, screened.extraDepositDueSteps(EXTRA_TRANSFER_ID, fee, SOME_ADDRESS_COOLDOWN,
        SOME_COOLDOWN_START_CLOCK));

      // then
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.REFUND_UNAVAILABLE);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList()).isEmpty();
    }

    @Test
    void shouldRestartTheCooldownWhenTheRefundIsPosted() {
      // when
      var actual = refundPosted(finishedCoolingExchange(), DAY_THREE);

      // then
      var cooldown = Objects.requireNonNull(actual.depositAddressCooldown());
      assertThat(record(actual).isSettled()).isTrue();
      assertThat(cooldown.endsAt()).isEqualTo(DAY_THREE.instant().plus(Duration.ofDays(7)));
      assertThat(cooldown.isReleased()).isFalse();
      assertThat(actual.extraDepositStep(EXTRA_TRANSFER_ID, new PostingTimeout(Duration.ofMinutes(5)),
        new RefundTimeout(Duration.ofHours(2)), new ScreeningTimeout(Duration.ofMinutes(30))))
        .isEqualTo(ExtraDepositStep.settledReleasingAt(cooldown.endsAt()));
    }

    @Test
    void shouldReleaseTheAddressAtTheRestartedEnd() {
      // given
      var restarted = refundPosted(finishedCoolingExchange(), DAY_THREE);
      var end = Objects.requireNonNull(restarted.depositAddressCooldown()).endsAt();

      // when
      var actual = restarted.releaseAddressAfterCooldown(end, Clock.fixed(end, ZoneOffset.UTC));

      // then
      assertThat(actual.event()).isEqualTo(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
      assertThat(Objects.requireNonNull(actual.exchange().depositAddressCooldown()).releasedAt()).isEqualTo(end);
      assertThat(actual.exchange().releaseAddressAfterCooldown(end, Clock.fixed(end, ZoneOffset.UTC)).event())
        .isNull();
    }

    @Test
    void shouldLeaveTheReleaseToTheLaterRecordWhenTheEndMovedAgain() {
      // given
      var restarted = refundPosted(finishedCoolingExchange(), DAY_THREE);
      var end = Objects.requireNonNull(restarted.depositAddressCooldown()).endsAt();
      var later = restarted.toBuilder().depositAddressCooldown(restarted.depositAddressCooldown()
        .restartedUntil(end.plus(Duration.ofDays(1)))).build();

      // when
      var actual = later.releaseAddressAfterCooldown(end, Clock.fixed(end, ZoneOffset.UTC));

      // then
      assertThat(actual).isEqualTo(new ExchangeChangeResult(later, null));
    }

    @Test
    void shouldHoldTheAddressForAnIrregularRecordStillOpenAtTheRestartedEnd() {
      // given
      var restarted = refundPosted(finishedCoolingExchange(), DAY_THREE);
      var other = new SeenDeposit("transfer-still-open", EXTRA_TRANSACTION_HASH, cryptoAmount("0.5", Asset.ETH), 0);
      var withOpen = last(restarted, restarted.depositSteps(other, REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        DAY_THREE));
      var end = Objects.requireNonNull(withOpen.depositAddressCooldown()).endsAt();

      // when
      var actual = withOpen.releaseAddressAfterCooldown(end, Clock.fixed(end, ZoneOffset.UTC));

      // then
      assertThat(actual.event()).isNull();
      assertThat(Objects.requireNonNull(actual.exchange().depositAddressCooldown()).heldBy())
        .isEqualTo("transfer-still-open");
      var held = actual.exchange();
      var depositId = held.requireExtraDeposit("transfer-still-open").publicId();
      var confirmed = last(held, held.depositSteps(new SeenDeposit("transfer-still-open", EXTRA_TRANSACTION_HASH,
        cryptoAmount("0.5", Asset.ETH), 12), REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS,
        Clock.fixed(end,
          ZoneOffset.UTC)));
      var triggered = last(confirmed, confirmed.extraDepositDueSteps("transfer-still-open", RefundFeeQuote.NOT_READ,
        SOME_ADDRESS_COOLDOWN, Clock.fixed(end, ZoneOffset.UTC)));
      var posted = last(triggered, triggered.extraDepositPostedSteps("transfer-still-open",
        triggered.requireExtraDeposit("transfer-still-open").awaitedReference().orElseThrow(),
        PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN, Clock.fixed(end, ZoneOffset.UTC)));
      var ordered = posted.orderExtraDeposit(depositId, closeOrder()).exchange();
      var closed = run(ordered, ordered.extraDepositDueSteps("transfer-still-open", RefundFeeQuote.NOT_READ,
        SOME_ADDRESS_COOLDOWN, Clock.fixed(end, ZoneOffset.UTC)));
      assertThat(closed.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .contains(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldHoldTheAddressAtTheCooldownsEndForARecordStillScreening() {
      // given
      var screening = screening(finishedCoolingExchange());

      // when
      var actual = screening.releaseAddress(SOME_COOLDOWN_END_CLOCK);

      // then
      assertThat(actual.event()).isNull();
      assertThat(Objects.requireNonNull(actual.exchange().depositAddressCooldown()).heldBy())
        .isEqualTo(EXTRA_TRANSFER_ID);
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"PROCEED", "HOLD"})
    void shouldReverseThePostingOfADepositDroppedAfterScreening(ScreeningDecision decision) {
      // given
      var screened = screened(finishedCoolingExchange(), decision);
      var dropped = last(screened, screened.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_COOLDOWN_START_CLOCK));

      // when
      var actual = run(dropped, dropped.extraDepositDueSteps(EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));

      // then
      var prefix = SOME_EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID);
      assertThat(record(actual.getLast().exchange()).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.DROP_POSTING_TRIGGERED);
      assertThat(actual.stream().map(ExchangeChangeResult::event).filter(Objects::nonNull).toList())
        .anyMatch(event -> event instanceof ExtraDepositPostingRequested posting
          && posting.reference().equals(prefix + ":DROPPED:1"));
    }

    @Test
    void shouldNotRestartTheCooldownForARecordDroppedBeforeItsPosting() {
      // given
      var opened = last(finishedCoolingExchange(), finishedCoolingExchange().depositSteps(sameAssetSeen(0),
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_COOLDOWN_START_CLOCK));

      // when
      var actual = last(opened, opened.dropExtraDepositSteps(EXTRA_TRANSFER_ID, DAY_THREE));

      // then
      assertThat(record(actual).getCurrentState()).isEqualTo(ExtraDeposit.Status.DROPPED);
      assertThat(actual.depositAddressCooldown()).isEqualTo(finishedCoolingExchange().depositAddressCooldown());
    }
  }

  static Stream<Exchange> doneExchanges() {
    return Stream.of(finishedCoolingExchange(), refundedCoolingExchange(), expiredCoolingExchange(),
      payoutPostedExchange());
  }

  static Stream<RefundFeeQuote> unusableFees() {
    return Stream.of(RefundFeeQuote.REFUSED, RefundFeeQuote.of(cryptoAmount("0.3", Asset.BTC)));
  }
}
