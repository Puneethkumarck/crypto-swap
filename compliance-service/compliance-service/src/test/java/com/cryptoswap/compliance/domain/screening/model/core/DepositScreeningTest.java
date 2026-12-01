package com.cryptoswap.compliance.domain.screening.model.core;

import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_SCREENING;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_TRANSACTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.common.model.CryptoAmount;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreenedEvent;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreeningRequestedEvent;
import com.cryptoswap.compliance.domain.screening.model.query.ComplianceRecord;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class DepositScreeningTest {

  @Test
  void shouldGiveEachNewEntryIdsOfItsOwn() {
    // given
    var other = DepositScreening.createNew(SOME_DEPOSIT_SCREENING.exchangeId(), SOME_DEPOSIT_SCREENING.reference(),
      SOME_DEPOSIT_TRANSACTION, ScreeningResult.FLAGGED, Decision.HOLD, SOME_DEPOSIT_SCREENING.screenedAt());

    // when / then
    assertThat(other.id()).isNotEqualTo(SOME_DEPOSIT_SCREENING.id()).isNotEqualTo(other.publicId());
    assertThat(other.publicId()).isNotEqualTo(SOME_DEPOSIT_SCREENING.publicId());
  }

  static Stream<Arguments> missingFields() {
    return Stream.of(
      Arguments.of("id", (UnaryOperator<DepositScreening.DepositScreeningBuilder>) b -> b.id(null)),
      Arguments.of("publicId", (UnaryOperator<DepositScreening.DepositScreeningBuilder>) b -> b.publicId(null)),
      Arguments.of("exchangeId", (UnaryOperator<DepositScreening.DepositScreeningBuilder>) b -> b.exchangeId(null)),
      Arguments.of("reference", (UnaryOperator<DepositScreening.DepositScreeningBuilder>) b -> b.reference(null)),
      Arguments.of("transaction",
        (UnaryOperator<DepositScreening.DepositScreeningBuilder>) b -> b.transaction(null)),
      Arguments.of("result", (UnaryOperator<DepositScreening.DepositScreeningBuilder>) b -> b.result(null)),
      Arguments.of("decision", (UnaryOperator<DepositScreening.DepositScreeningBuilder>) b -> b.decision(null)),
      Arguments.of("screenedAt", (UnaryOperator<DepositScreening.DepositScreeningBuilder>) b -> b.screenedAt(null)));
  }

  @ParameterizedTest
  @MethodSource("missingFields")
  void shouldRefuseAnEntryWithAMissingField(String field,
    UnaryOperator<DepositScreening.DepositScreeningBuilder> change) {
    // when / then
    assertThatThrownBy(() -> change.apply(SOME_DEPOSIT_SCREENING.toBuilder()).build())
      .isInstanceOf(NullPointerException.class)
      .hasMessage(field);
  }

  @Test
  void shouldTakeTheAssetOfATransactionFromItsAmount() {
    // given
    var transaction = new DepositTransaction("bc1q", "hash", new CryptoAmount(new BigDecimal("0.5"), Asset.BTC));

    // when
    var actual = transaction.asset();

    // then
    assertThat(actual).isEqualTo(Asset.BTC);
  }

  @Test
  void shouldRefuseATransactionWithAMissingField() {
    // when / then
    assertThatThrownBy(() -> new DepositTransaction(null, "hash", SOME_DEPOSIT_TRANSACTION.amount()))
      .hasMessage("depositAddress");
    assertThatThrownBy(() -> new DepositTransaction("0xabc", null, SOME_DEPOSIT_TRANSACTION.amount()))
      .hasMessage("transactionHash");
    assertThatThrownBy(() -> new DepositTransaction("0xabc", "hash", null)).hasMessage("amount");
  }

  @Test
  void shouldRefuseEventsWithAMissingField() {
    // given
    var exchangeId = UUID.randomUUID();

    // when / then
    assertThatThrownBy(() -> new DepositScreeningRequestedEvent(null, "ref", SOME_DEPOSIT_TRANSACTION))
      .hasMessage("exchangeId");
    assertThatThrownBy(() -> new DepositScreeningRequestedEvent(exchangeId, null, SOME_DEPOSIT_TRANSACTION))
      .hasMessage("reference");
    assertThatThrownBy(() -> new DepositScreeningRequestedEvent(exchangeId, "ref", null)).hasMessage("transaction");
    assertThatThrownBy(() -> new DepositScreenedEvent(null, "ref", Decision.HOLD)).hasMessage("exchangeId");
    assertThatThrownBy(() -> new DepositScreenedEvent(exchangeId, null, Decision.HOLD)).hasMessage("reference");
    assertThatThrownBy(() -> new DepositScreenedEvent(exchangeId, "ref", null)).hasMessage("decision");
  }

  @Test
  void shouldKeepAComplianceRecordFromChangingBehindItsBack() {
    // given
    var deposits = new ArrayList<>(List.of(SOME_DEPOSIT_SCREENING));
    var record = new ComplianceRecord(UUID.randomUUID(), List.of(), deposits, List.of(), List.of());

    // when
    deposits.clear();

    // then
    assertThat(record.depositScreenings()).containsExactly(SOME_DEPOSIT_SCREENING);
  }
}
