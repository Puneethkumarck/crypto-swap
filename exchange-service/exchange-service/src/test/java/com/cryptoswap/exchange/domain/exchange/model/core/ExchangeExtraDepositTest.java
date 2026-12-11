package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.addressKeptExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.firstSeenBy;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.sameAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositChanged;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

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
    var triggered = last(opened, opened.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
    var reference = triggered.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    return last(triggered, triggered.extraDepositPostedSteps(EXTRA_TRANSFER_ID, reference, PostingOutcome.POSTED,
      SOME_DEPOSIT_CLOCK));
  }

  private static ExtraDepositOrder closeOrder() {
    return new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE, CLOSE_KEY, null, "Returned by hand", "ops-alice", null,
      SOME_DEPOSIT_TIME, false);
  }

  private static Exchange closed(Exchange exchange, Clock clock) {
    var depositId = exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
    var ordered = exchange.orderExtraDeposit(depositId, closeOrder()).exchange();
    return last(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, clock));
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
      var actual = run(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));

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
      var actual = run(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_COOLDOWN_END_CLOCK));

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
      var actual = run(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_COOLDOWN_END_CLOCK));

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
}
