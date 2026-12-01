package com.cryptoswap.custody.domain.deposit.model.core;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.credit;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class IncomingTransferTest {

  @ParameterizedTest
  @CsvSource({"true, true, 1, true", "false, true, 1, false", "true, false, 1, false", "true, true, 0, false"})
  void shouldBeADepositOnlyWhenLiveIncomingAndCreditingUs(boolean incoming, boolean live, int credits,
    boolean expected) {
    // given
    var transfer = new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 0, incoming, live,
      credits == 0 ? List.of() : List.of(credit(SOME_ETH_ADDRESS, eth("1"))));

    // when / then
    assertThat(transfer.isDeposit()).isEqualTo(expected);
  }

  @Test
  void shouldRefuseNegativeConfirmations() {
    // when / then
    assertThatThrownBy(() -> new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, -1, true, true, List.of()))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A transfer has no negative confirmations: -1");
  }
}
