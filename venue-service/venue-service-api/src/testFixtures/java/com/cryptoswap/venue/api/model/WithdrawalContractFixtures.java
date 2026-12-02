package com.cryptoswap.venue.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.Builder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class WithdrawalContractFixtures {

  public static final UUID SOME_EXCHANGE_ID = UUID.fromString("5d2c9a51-3c0e-4f6b-9a7e-1f8b2c3d4e5f");
  public static final String SOME_WITHDRAWAL_REFERENCE = "withdrawal-5d2c9a51-1";
  public static final String SOME_RECIPIENT_ADDRESS = "0x52908400098527886E0F7030069857D2E4169EE7";

  public static final WithdrawCommand WITHDRAW_ETH_COMMAND = withdrawCommandBuilder().build();

  @Builder(builderMethodName = "newWithdrawCommand", builderClassName = "WithdrawCommandBuilder")
  private static WithdrawCommand withdrawCommand(UUID exchangeId, String idempotencyReference, Asset asset,
    BigDecimal amount, String address) {
    return new WithdrawCommand(exchangeId, idempotencyReference, asset, amount, address);
  }

  // Withdraws 0.5 ETH to SOME_RECIPIENT_ADDRESS; tests change what matters to them.
  public static WithdrawCommandBuilder withdrawCommandBuilder() {
    return newWithdrawCommand()
      .exchangeId(SOME_EXCHANGE_ID)
      .idempotencyReference(SOME_WITHDRAWAL_REFERENCE)
      .asset(Asset.ETH)
      .amount(new BigDecimal("0.5"))
      .address(SOME_RECIPIENT_ADDRESS);
  }

  // A withdrawal request for a new Exchange, so tests sharing a broker and a database never see each
  // other's records.
  public static WithdrawCommand aNewWithdrawCommand(Asset asset, String amount) {
    var exchangeId = UUID.randomUUID();
    return new WithdrawCommand(exchangeId, "withdrawal-" + exchangeId, asset, new BigDecimal(amount),
      SOME_RECIPIENT_ADDRESS);
  }
}
