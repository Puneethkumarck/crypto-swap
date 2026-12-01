package com.cryptoswap.venue.domain.depositwatch.model.core;

import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.EXCHANGE_ID;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.REFERENCE;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.REQUESTED_AT;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.REQUEST_CLOCK;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.TRANSACTION_HASH;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.WATCHING_SINCE_REQUEST;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.aWatchDeposit;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.openWatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.common.model.UserDetails;
import com.cryptoswap.venue.domain.depositwatch.model.DepositWatchChangeResult;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch.ExternalStatus;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch.Status;
import com.cryptoswap.venue.domain.depositwatch.model.events.DepositCredited;
import com.cryptoswap.venue.domain.exceptions.DepositWatchStateMachineException;
import com.cryptoswap.venue.domain.exceptions.UnusableCreditException;
import com.cryptoswap.venue.domain.statemachine.StateMachine.Transition;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DepositWatchTest {

  private static final Instant SEEN_AT = Instant.parse("2026-12-01T08:00:00Z");
  private static final Clock SEEN_CLOCK = Clock.fixed(SEEN_AT, ZoneOffset.UTC);
  private static final BigDecimal REPORTED = new BigDecimal("1250.50");
  private static final CryptoAmount AMOUNT = new CryptoAmount(new BigDecimal("1250.5"), Asset.USDT);
  private static final String REASON = "unusable credit";

  @Test
  void shouldCreateAWatchingWatchForTheRequest() {
    // when
    var watch = openWatch();

    // then
    assertThat(watch)
      .isEqualTo(DepositWatch.builder().id(watch.id()).publicId(watch.publicId()).exchangeId(EXCHANGE_ID)
        .idempotencyReference(REFERENCE).asset(Asset.USDT)
        .transactionHash(TRANSACTION_HASH).requestedAt(REQUESTED_AT).failedChecks(0)
        .statusHistory(List.of(WATCHING_SINCE_REQUEST)).build());
    assertThat(watch.getCurrentState()).isEqualTo(Status.WATCHING);
    assertThat(watch.isWatching()).isTrue();
    assertThat(watch.getIdentifier()).isEqualTo(watch.publicId());
  }

  @Test
  void shouldCreateEachWatchWithIdsOfItsOwn() {
    // when
    var first = DepositWatch.createNew(aWatchDeposit().build(), REQUEST_CLOCK);
    var second = DepositWatch.createNew(aWatchDeposit().build(), REQUEST_CLOCK);

    // then
    assertThat(List.of(first.id(), first.publicId(), second.id(), second.publicId())).doesNotHaveDuplicates();
  }

  @Test
  void shouldRefuseAWatchWithNoStatusHistory() {
    // given
    var builder = openWatch().toBuilder().statusHistory(List.of());

    // when / then
    assertThatThrownBy(builder::build)
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A deposit watch has at least one status");
  }

  @Test
  void shouldWatchTheSameDepositForTheSameExchangeOnly() {
    // given
    var watch = openWatch();

    // then
    assertThat(watch.watches(aWatchDeposit().build())).isTrue();
    assertThat(watch.watches(aWatchDeposit().exchangeId(UUID.randomUUID()).build())).isFalse();
    assertThat(watch.watches(aWatchDeposit().asset(Asset.USDC).build())).isFalse();
    assertThat(watch.watches(aWatchDeposit().transactionHash("0x" + "00".repeat(32)).build())).isFalse();
    assertThat(watch.watches(aWatchDeposit().transactionHash(TRANSACTION_HASH.toUpperCase(Locale.ROOT)
      .replace("0X", "0x")).build())).isTrue();
  }

  @Test
  void shouldCloseAsCreditedAndPublishTheCredit() {
    // given
    var watch = openWatch();

    // when
    var result = watch.credit(REPORTED, SEEN_CLOCK);

    // then
    assertThat(result).isEqualTo(new DepositWatchChangeResult(watch.toBuilder().creditedAmount(AMOUNT)
      .creditedAt(SEEN_AT).statusHistory(List.of(WATCHING_SINCE_REQUEST,
        new StatusHistory(Status.CREDITED, SEEN_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, null)))
      .build(),
      new DepositCredited(watch.publicId(), EXCHANGE_ID, REFERENCE, Asset.USDT, TRANSACTION_HASH, AMOUNT, SEEN_AT)));
    assertThat(result.depositWatch().isWatching()).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-1", "1.0000001"})
  void shouldRefuseACreditThatIsNotAPositiveAmountOfTheAsset(String reported) {
    // given
    var watch = openWatch();

    // when / then
    assertThatThrownBy(() -> watch.credit(new BigDecimal(reported), SEEN_CLOCK))
      .isInstanceOf(UnusableCreditException.class)
      .hasMessage("Watch %s credited %s, not a positive amount of USDT with at most 6 decimals", watch.publicId(),
        reported);
  }

  @Test
  void shouldAcceptACreditWithTrailingZerosBeyondTheAssetsDecimals() {
    // when
    var result = openWatch().credit(new BigDecimal("2.500000000"), SEEN_CLOCK);

    // then
    assertThat(result.depositWatch().creditedAmount()).isEqualTo(new CryptoAmount(new BigDecimal("2.5"), Asset.USDT));
  }

  @Test
  void shouldRefuseToCreditAClosedWatch() {
    // given
    var credited = openWatch().credit(REPORTED, SEEN_CLOCK).depositWatch();

    // when / then
    assertThatThrownBy(() -> credited.credit(REPORTED, SEEN_CLOCK))
      .isInstanceOf(DepositWatchStateMachineException.class)
      .hasMessage("Deposit watch %s cannot move from CREDITED to CREDITED", credited.publicId());
  }

  @Test
  void shouldCountAFailedCheckBelowTheLimitWithoutChangingStatus() {
    // given
    var watch = openWatch();

    // when
    var result = watch.recordFailedCheck(2, REASON, SEEN_CLOCK);

    // then
    assertThat(result).isEqualTo(new DepositWatchChangeResult(watch.toBuilder().failedChecks(1).build(), null));
  }

  @Test
  void shouldFailTheWatchAtTheLimitAndPublishNothing() {
    // given
    var watch = openWatch().recordFailedCheck(2, REASON, SEEN_CLOCK).depositWatch();

    // when
    var result = watch.recordFailedCheck(2, REASON, SEEN_CLOCK);

    // then
    assertThat(result).isEqualTo(new DepositWatchChangeResult(watch.toBuilder().failedChecks(2)
      .statusHistory(List.of(WATCHING_SINCE_REQUEST,
        new StatusHistory(Status.FAILED, SEEN_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, REASON)))
      .build(), null));
    assertThat(result.depositWatch().getCurrentState()).isEqualTo(Status.FAILED);
  }

  @Test
  void shouldRefuseToCountAFailedCheckOfAClosedWatch() {
    // given
    var failed = openWatch().recordFailedCheck(1, REASON, SEEN_CLOCK).depositWatch();

    // when / then
    assertThatThrownBy(() -> failed.recordFailedCheck(1, REASON, SEEN_CLOCK))
      .isInstanceOf(DepositWatchStateMachineException.class)
      .hasMessage("Deposit watch %s cannot move from FAILED to FAILED", failed.publicId());
  }

  // ADR-0011: the state machine allows exactly its listed transitions.
  @Test
  void shouldAllowExactlyTheListedTransitions() {
    // when
    var transitions = DepositWatch.STATE_MACHINE.transitions();

    // then
    assertThat(transitions).containsExactlyInAnyOrder(new Transition<>(Status.WATCHING, Status.CREDITED),
      new Transition<>(Status.WATCHING, Status.FAILED));
  }

  @Test
  void shouldMarkOnlyTheClosingExternalStatusesFinal() {
    // when
    var finals = Arrays.stream(ExternalStatus.values()).filter(ExternalStatus::isFinalState).toList();

    // then
    assertThat(finals).containsExactly(ExternalStatus.COMPLETED, ExternalStatus.FAILED);
  }

  // ADR-0011: every internal status maps to exactly one external status.
  @Test
  void shouldMapEachStatusToOneExternalStatus() {
    // when
    var external = Arrays.stream(Status.values()).collect(Collectors.toMap(Function.identity(), Status::external));

    // then
    assertThat(external).isEqualTo(Map.of(Status.WATCHING, ExternalStatus.PROCESSING, Status.CREDITED,
      ExternalStatus.COMPLETED, Status.FAILED, ExternalStatus.FAILED));
  }
}
