package com.cryptoswap.custody.domain.deposit.model.core;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.CONFIRMED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.CONFIRM_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.FIRST_SEEN_AT;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.OTHER_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SEEN_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.credit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.deposit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DepositTest {

  @Test
  void shouldRecordADepositAsTheVendorReportsItWhenFirstSeen() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));

    // when
    var actual = Deposit.firstSeen(deposit(0, credit), credit, SOME_EXCHANGE_ID, SEEN_CLOCK);

    // then
    var expected = new Deposit(actual.id(), SOME_TRANSFER_ID, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID, eth("0.5"),
      SOME_TX_HASH, 0, FIRST_SEEN_AT, FIRST_SEEN_AT, null);
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldTakeTheVendorsLatestReportWhenConfirmationsRise() {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 0);
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    var later = new IncomingTransfer(SOME_TRANSFER_ID, OTHER_TX_HASH, 3, true, true, List.of(credit));

    // when
    var actual = seen.confirmedFurther(later, credit, CONFIRM_CLOCK);

    // then
    var expected = new Deposit(seen.id(), SOME_TRANSFER_ID, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID, eth("0.5"),
      OTHER_TX_HASH, 3, FIRST_SEEN_AT, CONFIRMED_AT, null);
    assertThat(actual).contains(expected);
  }

  @Test
  void shouldKeepItsInstantsToTheMicrosecondAsTheDatabaseDoes() {
    // given
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));
    var clock = Clock.fixed(Instant.parse("2026-12-01T09:00:00.123456789Z"), ZoneOffset.UTC);

    // when
    var actual = Deposit.firstSeen(deposit(0, credit), credit, SOME_EXCHANGE_ID, clock);

    // then
    assertThat(List.of(actual.firstSeenAt(), actual.updatedAt()))
      .containsOnly(Instant.parse("2026-12-01T09:00:00.123456Z"));
  }

  @ParameterizedTest
  @ValueSource(ints = {2, 3})
  void shouldChangeNothingWhenConfirmationsDoNotRise(int reported) {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 3);
    var credit = credit(SOME_ETH_ADDRESS, eth("0.5"));

    // when
    var actual = seen.confirmedFurther(deposit(reported, credit), credit, CONFIRM_CLOCK);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAnnounceTheDepositWithItsExchange() {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), SOME_EXCHANGE_ID, 1);

    // when
    var actual = seen.notified();

    // then
    var expected = new DepositNotified(SOME_EXCHANGE_ID, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 1,
      eth("0.5"), FIRST_SEEN_AT);
    assertThat(actual).isEqualTo(expected);
    assertThat(actual.key()).isEqualTo(SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldKeyADepositNoExchangeHoldsByItsAddress() {
    // given
    var seen = seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 0);

    // when
    var actual = seen.notified();

    // then
    assertThat(actual.exchangeId()).isNull();
    assertThat(actual.key()).isEqualTo(SOME_ETH_ADDRESS);
  }
}
