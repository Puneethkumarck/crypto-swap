package com.cryptoswap.exchange.domain.exchange.model.core;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.Sha256;
import lombok.NoArgsConstructor;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class ScreeningReferences {

  private static final int KEY_HASH_LENGTH = 16;

  public enum RefundAddressSource {

    GUEST("G"), OPERATOR("O"), RELEASE("R");

    private final String letter;

    RefundAddressSource(String letter) {
      this.letter = letter;
    }
  }

  public static String recipientAddress(UUID exchangeId) {
    return exchangeId + ":RECIPIENT_ADDRESS";
  }

  public static String refundAddressAtCreation(UUID exchangeId) {
    return exchangeId + ":REFUND_ADDRESS:CREATION";
  }

  public static String extraDepositReturn(UUID exchangeId, UUID depositId, String idempotencyKey, String address) {
    return exchangeId + ":RETURN_DESTINATION:X"
      + Sha256.hex(depositId + "\n" + idempotencyKey + "\n" + address).substring(0, KEY_HASH_LENGTH);
  }

  public static String unassignedDepositReturn(UUID depositId, String idempotencyKey, String address) {
    return depositId + ":RETURN_DESTINATION:U"
      + Sha256.hex(idempotencyKey + "\n" + address).substring(0, KEY_HASH_LENGTH);
  }

  public static String refundAddress(UUID exchangeId, RefundAddressSource source, String idempotencyKey,
    String address) {
    return exchangeId + ":REFUND_ADDRESS:" + source.letter
      + Sha256.hex(idempotencyKey + "\n" + address).substring(0, KEY_HASH_LENGTH);
  }
}
