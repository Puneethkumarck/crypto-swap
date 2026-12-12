package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Sha256;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences.RefundAddressSource;
import java.util.List;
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
}
