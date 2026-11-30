package com.cryptoswap.custody.domain.depositaddress.model;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGNED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ASSIGN_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ISSUED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.ISSUE_CLOCK;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import org.junit.jupiter.api.Test;

class DepositAddressTest {

  @Test
  void shouldIssueAFreeAddress() {
    // given
    var expected = DepositAddress.builder()
      .asset(Asset.ETH)
      .address(SOME_ETH_ADDRESS)
      .issuedAt(ISSUED_AT)
      .build();

    // when
    var actual = DepositAddress.issue(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id").isEqualTo(expected);
    assertThat(actual.id()).isNotNull();
    assertThat(actual.isHeld()).isFalse();
  }

  @Test
  void shouldGiveEachIssuedAddressItsOwnId() {
    // when
    var first = DepositAddress.issue(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK);
    var second = DepositAddress.issue(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK);

    // then
    assertThat(first.id()).isNotEqualTo(second.id());
  }

  @Test
  void shouldAssignAFreeAddressToAnExchange() {
    // given
    var free = DepositAddress.issue(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK);
    var expected = free.toBuilder().exchangeId(SOME_EXCHANGE_ID).assignedAt(ASSIGNED_AT).build();

    // when
    var actual = free.assignTo(SOME_EXCHANGE_ID, ASSIGN_CLOCK);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    assertThat(actual.isHeld()).isTrue();
    assertThat(actual.isHeldBy(SOME_EXCHANGE_ID)).isTrue();
    assertThat(actual.isHeldBy(OTHER_EXCHANGE_ID)).isFalse();
  }

  @Test
  void shouldRefuseToAssignAHeldAddress() {
    // given
    var held = DepositAddress.issue(Asset.ETH, SOME_ETH_ADDRESS, ISSUE_CLOCK).assignTo(SOME_EXCHANGE_ID, ASSIGN_CLOCK);

    // when / then
    assertThatThrownBy(() -> held.assignTo(OTHER_EXCHANGE_ID, ASSIGN_CLOCK))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Deposit Address %s is already held by Exchange %s".formatted(held.id(), SOME_EXCHANGE_ID));
  }
}
