package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_START;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_KEEPING_TRANSFER_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class DepositAddressCooldownTest {

  @Test
  void shouldEndAtTheGivenTimeKeptToTheMicrosecond() {
    // given
    var expected = new DepositAddressCooldown(Instant.parse("2026-12-17T10:00:00.123456Z"), null, null, null);

    // when
    var actual = DepositAddressCooldown.endingAt(Instant.parse("2026-12-17T10:00:00.123456789Z"));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRecordTheReleaseKeptToTheMicrosecond() {
    // given
    var expected = new DepositAddressCooldown(SOME_COOLDOWN_END, Instant.parse("2026-12-17T10:00:00.123456Z"), null,
      null);

    // when
    var actual = DepositAddressCooldown.endingAt(SOME_COOLDOWN_END)
      .released(Instant.parse("2026-12-17T10:00:00.123456789Z"));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRecordTheTransferKeepingTheAddressWithItsTime() {
    // given
    var expected = new DepositAddressCooldown(SOME_COOLDOWN_END, null, SOME_KEEPING_TRANSFER_ID, SOME_COOLDOWN_START);

    // when
    var actual = DepositAddressCooldown.endingAt(SOME_COOLDOWN_END)
      .heldBy(SOME_KEEPING_TRANSFER_ID, SOME_COOLDOWN_START);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseAKeepingTransferWithoutItsTime() {
    // when / then
    assertThatThrownBy(() -> new DepositAddressCooldown(SOME_COOLDOWN_END, null, SOME_KEEPING_TRANSFER_ID, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A transfer keeping the address and its time come together");
  }

  @Test
  void shouldRefuseAnAddressBothReleasedAndKept() {
    // when / then
    assertThatThrownBy(() -> new DepositAddressCooldown(SOME_COOLDOWN_END, SOME_COOLDOWN_END,
      SOME_KEEPING_TRANSFER_ID, SOME_COOLDOWN_START))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Deposit Address is released or kept, never both");
  }
}
