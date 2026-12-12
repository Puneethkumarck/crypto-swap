package com.cryptoswap.ledger.domain.posting.model.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class AccountTest {

  private record AccountSide(Account account, Side normalSide) {
  }

  @Test
  void shouldHoldTheNineAccountsWithTheirNormalSides() {
    // given
    var expected = List.of(
      new AccountSide(Account.CUSTODY, Side.DEBIT),
      new AccountSide(Account.VENUE, Side.DEBIT),
      new AccountSide(Account.HOLDING_WALLET, Side.DEBIT),
      new AccountSide(Account.NETWORK_FEES, Side.DEBIT),
      new AccountSide(Account.VENUE_FEES, Side.DEBIT),
      new AccountSide(Account.MARGIN, Side.CREDIT),
      new AccountSide(Account.OWED_TO_GUESTS, Side.CREDIT),
      new AccountSide(Account.OWED_TO_UNKNOWN_SENDERS, Side.CREDIT),
      new AccountSide(Account.LOSSES, Side.DEBIT));

    // when
    var actual = Arrays.stream(Account.values()).map(account -> new AccountSide(account, account.normalSide()))
      .toList();

    // then
    assertThat(actual).isEqualTo(expected);
  }
}
