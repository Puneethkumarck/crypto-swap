package com.cryptoswap.venue.domain.depositwatch.model.core;

import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.EXCHANGE_ID;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.REFERENCE;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.REQUESTED_AT;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.REQUEST_CLOCK;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.TRANSACTION_HASH;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.aWatchDeposit;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.openWatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.depositwatch.model.events.DepositCredited;
import com.cryptoswap.venue.domain.exceptions.DepositWatchTransitionException;
import com.cryptoswap.venue.domain.exceptions.UnusableCreditException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DepositWatchTest {

  private static final Instant SEEN_AT = Instant.parse("2026-12-01T08:00:00Z");
  private static final Clock SEEN_CLOCK = Clock.fixed(SEEN_AT, ZoneOffset.UTC);
  private static final BigDecimal REPORTED = new BigDecimal("1250.50");
  private static final CryptoAmount AMOUNT = new CryptoAmount(new BigDecimal("1250.5"), Asset.USDT);

  @Test
  void shouldOpenAWatchForTheRequest() {
    // when
    var watch = openWatch();

    // then
    assertThat(watch).usingRecursiveComparison().ignoringFields("id")
      .isEqualTo(DepositWatch.builder().exchangeId(EXCHANGE_ID).idempotencyReference(REFERENCE).asset(Asset.USDT)
        .transactionHash(TRANSACTION_HASH).status(DepositWatchStatus.WATCHING).requestedAt(REQUESTED_AT)
        .failedChecks(0).build());
    assertThat(watch.id()).isNotNull();
    assertThat(watch.isWatching()).isTrue();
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
  void shouldCloseAsCreditedWithTheAmountAndTheTimeSeen() {
    // when
    var credited = openWatch().credit(REPORTED, SEEN_CLOCK);

    // then
    assertThat(credited.status()).isEqualTo(DepositWatchStatus.CREDITED);
    assertThat(credited.isWatching()).isFalse();
    assertThat(credited.credited()).isEqualTo(
      new DepositCredited(EXCHANGE_ID, REFERENCE, Asset.USDT, TRANSACTION_HASH, AMOUNT, SEEN_AT));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-1", "1.0000001"})
  void shouldRefuseACreditThatIsNotAPositiveAmountOfTheAsset(String reported) {
    // given
    var watch = openWatch();

    // when / then
    assertThatThrownBy(() -> watch.credit(new BigDecimal(reported), SEEN_CLOCK))
      .isInstanceOf(UnusableCreditException.class)
      .hasMessage("Watch %s credited %s, not a positive amount of USDT with at most 6 decimals", watch.id(),
        reported);
  }

  @Test
  void shouldAcceptACreditWithTrailingZerosBeyondTheAssetsDecimals() {
    // when
    var credited = openWatch().credit(new BigDecimal("2.500000000"), SEEN_CLOCK);

    // then
    assertThat(credited.creditedAmount()).isEqualTo(new CryptoAmount(new BigDecimal("2.5"), Asset.USDT));
  }

  @Test
  void shouldRefuseToCreditAClosedWatch() {
    // given
    var credited = openWatch().credit(REPORTED, SEEN_CLOCK);

    // when / then
    assertThatThrownBy(() -> credited.credit(REPORTED, SEEN_CLOCK))
      .isInstanceOf(DepositWatchTransitionException.class)
      .hasMessageEndingWith("is CREDITED, not WATCHING");
  }

  @Test
  void shouldCountFailedChecksAndFailAtTheLimit() {
    // given
    var watch = openWatch();

    // when
    var once = watch.recordFailedCheck(2);
    var twice = once.recordFailedCheck(2);

    // then
    assertThat(once.failedChecks()).isEqualTo(1);
    assertThat(once.status()).isEqualTo(DepositWatchStatus.WATCHING);
    assertThat(twice.failedChecks()).isEqualTo(2);
    assertThat(twice.status()).isEqualTo(DepositWatchStatus.FAILED);
    assertThatThrownBy(() -> twice.recordFailedCheck(2)).isInstanceOf(DepositWatchTransitionException.class);
  }

  @Test
  void shouldHaveNoCreditWhileWatching() {
    // when / then
    assertThatThrownBy(() -> openWatch().credited())
      .isInstanceOf(IllegalStateException.class)
      .hasMessageEndingWith("is WATCHING, not CREDITED");
  }

  @Test
  void shouldOpenEachWatchWithItsOwnId() {
    // when
    var first = DepositWatch.open(aWatchDeposit().build(), REQUEST_CLOCK);
    var second = DepositWatch.open(aWatchDeposit().build(), REQUEST_CLOCK);

    // then
    assertThat(first.id()).isNotEqualTo(second.id());
  }
}
