package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Sha256;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences.RefundAddressSource;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ScreeningReferencesTest {

  @Test
  void shouldNameTheRecipientAndTheRefundAddressAtCreationByTheExchange() {
    // when
    var actual = List.of(ScreeningReferences.recipientAddress(SOME_EXCHANGE_ID),
      ScreeningReferences.refundAddressAtCreation(SOME_EXCHANGE_ID));

    // then
    assertThat(actual).containsExactly(SOME_EXCHANGE_ID + ":RECIPIENT_ADDRESS",
      SOME_EXCHANGE_ID + ":REFUND_ADDRESS:CREATION");
  }

  @ParameterizedTest
  @CsvSource({"GUEST, G", "OPERATOR, O", "RELEASE, R"})
  void shouldNameARefundAddressByItsSourceAndAHashOfItsKeyAndAddress(RefundAddressSource source, String letter) {
    // given
    var key = "k".repeat(128);

    // when
    var actual = ScreeningReferences.refundAddress(SOME_EXCHANGE_ID, source, key, "bc1qaddress");

    // then
    assertThat(actual).isEqualTo(SOME_EXCHANGE_ID + ":REFUND_ADDRESS:" + letter
      + Sha256.hex(key + "\n" + "bc1qaddress").substring(0, 16))
      .hasSizeLessThanOrEqualTo(128);
  }

  @Test
  void shouldGiveAnotherKeyOrAnotherAddressAnotherReference() {
    // when
    var actual = List.of(
      ScreeningReferences.refundAddress(SOME_EXCHANGE_ID, RefundAddressSource.GUEST, "key-1", "bc1qaddress"),
      ScreeningReferences.refundAddress(SOME_EXCHANGE_ID, RefundAddressSource.GUEST, "key-2", "bc1qaddress"),
      ScreeningReferences.refundAddress(SOME_EXCHANGE_ID, RefundAddressSource.GUEST, "key-1", "bc1qother"));

    // then
    assertThat(actual).doesNotHaveDuplicates();
  }

  @Test
  void shouldNameAReturnDestinationByItsDepositKeyAndAddress() {
    // given
    var depositId = UUID.fromString("7c2e9f41-3b6a-4d8e-a1f0-5e9b2c7d4a63");

    // when
    var actual = List.of(ScreeningReferences.extraDepositReturn(SOME_EXCHANGE_ID, depositId, "k", "a"),
      ScreeningReferences.unassignedDepositReturn(depositId, "k", "a"));

    // then
    assertThat(actual).containsExactly(
      SOME_EXCHANGE_ID + ":RETURN_DESTINATION:X" + Sha256.hex(depositId + "\nk\na").substring(0, 16),
      depositId + ":RETURN_DESTINATION:U" + Sha256.hex("k\na").substring(0, 16));
  }

  @Test
  void shouldGiveAnotherReturnOrderAnotherReference() {
    // given
    var depositId = UUID.fromString("7c2e9f41-3b6a-4d8e-a1f0-5e9b2c7d4a63");

    // when
    var actual = List.of(ScreeningReferences.unassignedDepositReturn(depositId, "k", "a"),
      ScreeningReferences.unassignedDepositReturn(depositId, "k2", "a"),
      ScreeningReferences.unassignedDepositReturn(depositId, "k", "b"),
      ScreeningReferences.extraDepositReturn(SOME_EXCHANGE_ID, depositId, "k", "a"),
      ScreeningReferences.extraDepositReturn(SOME_EXCHANGE_ID, UUID.randomUUID(), "k", "a"));

    // then
    assertThat(actual).doesNotHaveDuplicates();
  }
}
