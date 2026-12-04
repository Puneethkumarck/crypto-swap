package com.cryptoswap.venue.domain.venueorder.model.core;

import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.CLAIM;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.REQUESTED_AT;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.REQUEST_CLOCK;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SELL_ETH_FOR_USDT;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SETTLED_AT;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SETTLE_CLOCK;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SOME_FILL;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SOME_REJECTION;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.TRIGGERED_AT_REQUEST;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.VENUE_ORDER_REFERENCE;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.aPlaceVenueOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.completedOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.failedOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.newOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.venueFill;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.common.model.UserDetails;
import com.cryptoswap.venue.domain.exceptions.VenueOrderRuleViolationException;
import com.cryptoswap.venue.domain.exceptions.VenueOrderStateMachineException;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.statemachine.StateMachine.Transition;
import com.cryptoswap.venue.domain.venueorder.model.VenueOrderChangeResult;
import com.cryptoswap.venue.domain.venueorder.model.events.VenueOrderSettled;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VenueOrderTest {

  private static CryptoAmount eth(String value) {
    return new CryptoAmount(new BigDecimal(value), Asset.ETH);
  }

  private static CryptoAmount usdt(String value) {
    return new CryptoAmount(new BigDecimal(value), Asset.USDT);
  }

  private static StatusHistory settledAs(VenueOrder.Status status, String reason) {
    return new StatusHistory(status, SETTLED_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, reason);
  }

  @Test
  void shouldRecordANewOrderInFlightAndClaimedByItsDelivery() {
    // given
    var expected = VenueOrder.builder()
      .id(UUID.randomUUID())
      .publicId(UUID.randomUUID())
      .exchangeId(SELL_ETH_FOR_USDT.exchangeId())
      .idempotencyReference(SELL_ETH_FOR_USDT.idempotencyReference())
      .amount(eth("0.5"))
      .receiveAsset(Asset.USDT)
      .requestedAt(REQUESTED_AT)
      .claimedUntil(REQUESTED_AT.plus(CLAIM))
      .statusHistory(List.of(TRIGGERED_AT_REQUEST))
      .build();

    // when
    var order = VenueOrder.createNew(SELL_ETH_FOR_USDT, REQUEST_CLOCK, CLAIM);

    // then
    assertThat(order).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(expected);
  }

  @Test
  void shouldAllowExactlyItsListedTransitions() {
    // when
    var transitions = VenueOrder.STATE_MACHINE.transitions();

    // then
    assertThat(transitions).containsExactlyInAnyOrder(
      new Transition<>(VenueOrder.Status.PLACE_TRIGGERED, VenueOrder.Status.PLACE_COMPLETED),
      new Transition<>(VenueOrder.Status.PLACE_TRIGGERED, VenueOrder.Status.PLACE_FAILED));
  }

  @ParameterizedTest
  @CsvSource({"PLACE_TRIGGERED,PROCESSING", "PLACE_COMPLETED,COMPLETED", "PLACE_FAILED,FAILED"})
  void shouldMapEachStatusToOneExternalStatus(VenueOrder.Status status, VenueOrder.ExternalStatus external) {
    // when
    var mapped = status.external();

    // then
    assertThat(mapped).isEqualTo(external);
  }

  @Test
  void shouldGiveTheMarketOrderUnderItsPublicId() {
    // given
    var order = newOrder();

    // when
    var marketOrder = order.order();

    // then
    assertThat(marketOrder).isEqualTo(new MarketOrder(order.publicId().toString(), new Pair(Asset.ETH, Asset.USDT),
      eth("0.5")));
  }

  @Nested
  class WhenCompleted {

    @Test
    void shouldRecordTheFillAndPublishTheResult() {
      // given
      var order = newOrder();
      var expected = order.toBuilder()
        .venueOrderReference(VENUE_ORDER_REFERENCE)
        .sold(eth("0.5"))
        .proceeds(usdt("1500.25"))
        .venueFee(usdt("1.500125"))
        .tradableRemainder(eth("0"))
        .settledAt(SETTLED_AT)
        .claimedUntil(null)
        .statusHistory(List.of(TRIGGERED_AT_REQUEST, settledAs(VenueOrder.Status.PLACE_COMPLETED, null)))
        .build();

      // when
      var result = order.complete(SOME_FILL, SETTLE_CLOCK);

      // then
      assertThat(result).usingRecursiveComparison().isEqualTo(new VenueOrderChangeResult(expected,
        new VenueOrderSettled(order.publicId(), order.exchangeId(), order.idempotencyReference(), Asset.ETH,
          Asset.USDT, eth("0.5"), true, VENUE_ORDER_REFERENCE, eth("0.5"), eth("0"), usdt("1500.25"),
          usdt("1.500125"), new BigDecimal("3000.5"), null, SETTLED_AT, eth("0"))));
    }

    @Test
    void shouldReportTheUnfilledRemainderOfAPartFill() {
      // given
      var order = newOrder(aPlaceVenueOrder().amount(eth("2")).build());
      var fill = venueFill("1.2", "3600", "3.6", "0.8");
      record Remainders(@Nullable CryptoAmount unfilled, @Nullable CryptoAmount tradable) {
      }

      // when
      var completed = order.complete(fill, SETTLE_CLOCK).venueOrder();

      // then
      assertThat(new Remainders(completed.unfilled(), completed.tradableRemainder()))
        .isEqualTo(new Remainders(eth("0.8"), eth("0.8")));
    }

    @Test
    void shouldRoundTheTradableRemainderDownToTheAsset() {
      // given
      var order = newOrder(aPlaceVenueOrder().amount(usdt("1000")).receiveAsset(Asset.BTC).build());
      var fill = venueFill("600.0000001", "0.012", "0.000012", "399.9999999");

      // when
      var completed = order.complete(fill, SETTLE_CLOCK).venueOrder();

      // then
      assertThat(completed.tradableRemainder()).isEqualTo(usdt("399.999999"));
    }

    @Test
    void shouldHoldTheTradableRemainderToWhatWasNotSold() {
      // given
      var order = newOrder();
      var fill = venueFill("0.2", "600", "0.6", "0.4");

      // when
      var completed = order.complete(fill, SETTLE_CLOCK).venueOrder();

      // then
      assertThat(completed.tradableRemainder()).isEqualTo(eth("0.3"));
    }

    @Test
    void shouldReportTheWholeAmountUnfilledAndNoPriceWhenNothingSold() {
      // given
      var order = newOrder();
      var fill = venueFill("0", "0", "0", "0.5");

      // when
      var event = order.complete(fill, SETTLE_CLOCK).event();

      // then
      assertThat(event).usingRecursiveComparison().isEqualTo(new VenueOrderSettled(order.publicId(),
        order.exchangeId(), order.idempotencyReference(), Asset.ETH, Asset.USDT, eth("0.5"), true,
        VENUE_ORDER_REFERENCE, eth("0"), eth("0.5"), usdt("0"), usdt("0"), null, null, SETTLED_AT, eth("0.5")));
    }

    @Test
    void shouldRoundFiguresFinerThanTheAssetTowardHoldingMore() {
      // given
      var order = newOrder(aPlaceVenueOrder().amount(usdt("1000")).receiveAsset(Asset.BTC).build());
      var fill = new VenueFill(VENUE_ORDER_REFERENCE, new BigDecimal("999.12345678"), new BigDecimal("0.0123456789"),
        new BigDecimal("0.0000123412"), BigDecimal.ZERO);
      record Figures(CryptoAmount sold, CryptoAmount proceeds, CryptoAmount fee) {
      }

      // when
      var completed = order.complete(fill, SETTLE_CLOCK).venueOrder();

      // then
      assertThat(new Figures(completed.sold(), completed.proceeds(), completed.venueFee())).isEqualTo(new Figures(
        usdt("999.123457"), new CryptoAmount(new BigDecimal("0.01234567"), Asset.BTC),
        new CryptoAmount(new BigDecimal("0.00001235"), Asset.BTC)));
    }

    @Test
    void shouldRefuseAFillThatSoldMoreThanAsked() {
      // given
      var fill = new VenueFill(VENUE_ORDER_REFERENCE, new BigDecimal("0.6"), BigDecimal.ONE, BigDecimal.ZERO,
        BigDecimal.ZERO);
      var order = newOrder();

      // when / then
      assertThatThrownBy(() -> order.complete(fill, SETTLE_CLOCK))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Venue Order %s sold 0.6, more than the 0.5 asked".formatted(order.publicId()));
    }

    @Test
    void shouldRefuseToSettleItAgain() {
      // given
      var order = completedOrder();

      // when / then
      assertThatThrownBy(() -> order.complete(SOME_FILL, SETTLE_CLOCK))
        .isInstanceOf(VenueOrderStateMachineException.class)
        .hasMessage("Venue Order %s cannot move from PLACE_COMPLETED to PLACE_COMPLETED".formatted(order.publicId()));
    }
  }

  @Nested
  class WhenFailed {

    @Test
    void shouldRecordTheReasonAndPublishTheResult() {
      // given
      var order = newOrder();
      var expected = order.toBuilder()
        .failureReason(SOME_REJECTION)
        .settledAt(SETTLED_AT)
        .claimedUntil(null)
        .statusHistory(List.of(TRIGGERED_AT_REQUEST, settledAs(VenueOrder.Status.PLACE_FAILED, SOME_REJECTION)))
        .build();

      // when
      var result = order.fail(SOME_REJECTION, SETTLE_CLOCK);

      // then
      assertThat(result).usingRecursiveComparison().isEqualTo(new VenueOrderChangeResult(expected,
        new VenueOrderSettled(order.publicId(), order.exchangeId(), order.idempotencyReference(), Asset.ETH,
          Asset.USDT, eth("0.5"), false, null, null, null, null, null, null, SOME_REJECTION, SETTLED_AT, null)));
    }

    @Test
    void shouldCutALongReasonTo255Characters() {
      // given
      var reason = "r".repeat(300);

      // when
      var failed = newOrder().fail(reason, SETTLE_CLOCK).venueOrder();

      // then
      assertThat(failed.failureReason()).isEqualTo("r".repeat(252) + "...");
    }

    @Test
    void shouldNotSplitACharacterWhenCuttingTheReason() {
      // given
      var reason = "r".repeat(251) + "😀" + "r".repeat(10);

      // when
      var bounded = VenueOrder.bounded(reason);

      // then
      assertThat(bounded).isEqualTo("r".repeat(251) + "...");
    }

    @Test
    void shouldRefuseToFailASettledOrder() {
      // given
      var order = failedOrder();

      // when / then
      assertThatThrownBy(() -> order.fail(SOME_REJECTION, SETTLE_CLOCK))
        .isInstanceOf(VenueOrderStateMachineException.class)
        .hasMessage("Venue Order %s cannot move from PLACE_FAILED to PLACE_FAILED".formatted(order.publicId()));
    }
  }

  @Nested
  class ClaimTests {

    @Test
    void shouldBeClaimedUntilTheClaimEnds() {
      // given
      var order = newOrder();
      record Claimed(boolean atRequest, boolean afterClaim) {
      }

      // when
      var claimed = new Claimed(order.isClaimedAt(REQUESTED_AT), order.isClaimedAt(CLAIM_ENDED_CLOCK.instant()));

      // then
      assertThat(claimed).isEqualTo(new Claimed(true, false));
    }

    @Test
    void shouldBeClaimedAgainFromNow() {
      // given
      var order = newOrder().unclaim().venueOrder();

      // when
      var claimed = order.claim(CLAIM_ENDED_CLOCK, CLAIM).venueOrder();

      // then
      assertThat(claimed).usingRecursiveComparison()
        .isEqualTo(order.toBuilder().claimedUntil(CLAIM_ENDED_CLOCK.instant().plus(CLAIM)).build());
    }

    @Test
    void shouldKeepTheFirstAttemptsTimeAndClaimItAgain() {
      // given
      var attempted = newOrder().recordPlacementAttempt(REQUEST_CLOCK, CLAIM).venueOrder();

      // when
      var again = attempted.recordPlacementAttempt(CLAIM_ENDED_CLOCK, CLAIM).venueOrder();

      // then
      assertThat(again).usingRecursiveComparison().isEqualTo(attempted.toBuilder()
        .placementAttemptedAt(REQUESTED_AT).claimedUntil(CLAIM_ENDED_CLOCK.instant().plus(CLAIM)).build());
    }

    @Test
    void shouldForgetTheAttempt() {
      // given
      var attempted = newOrder().recordPlacementAttempt(REQUEST_CLOCK, CLAIM).venueOrder();

      // when
      var forgotten = attempted.forgetPlacementAttempt().venueOrder();

      // then
      assertThat(forgotten.placementAttempted()).isFalse();
    }

    @Test
    void shouldRefuseToClaimASettledOrder() {
      // given
      var order = completedOrder();

      // when / then
      assertThatThrownBy(() -> order.claim(CLAIM_ENDED_CLOCK, CLAIM))
        .isInstanceOf(VenueOrderRuleViolationException.class)
        .hasMessage("Venue Order %s is PLACE_COMPLETED, not in flight".formatted(order.publicId()));
    }
  }

  @Nested
  class MatchingTests {

    @Test
    void shouldMatchTheSameRequestWithTheAmountWrittenAnotherWay() {
      // given
      var order = newOrder();

      // when
      var matches = order.matches(aPlaceVenueOrder().amount(eth("0.50")).build());

      // then
      assertThat(matches).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"other-exchange,ETH,0.5,USDT", "same,BTC,0.5,USDT", "same,ETH,0.6,USDT", "same,ETH,0.5,USDC"})
    void shouldNotMatchAnotherOrder(String exchange, Asset sendAsset, String amount, Asset receiveAsset) {
      // given
      var order = newOrder();
      var request = aPlaceVenueOrder()
        .exchangeId("same".equals(exchange) ? order.exchangeId() : UUID.randomUUID())
        .amount(new CryptoAmount(new BigDecimal(amount), sendAsset))
        .receiveAsset(receiveAsset)
        .build();

      // when
      var matches = order.matches(request);

      // then
      assertThat(matches).isFalse();
    }
  }
}
