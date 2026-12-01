package com.cryptoswap.compliance.infrastructure.db.screening.mapper;

import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_SCREENING;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.depositScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.common.model.CryptoAmount;
import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import com.cryptoswap.compliance.infrastructure.db.screening.DepositScreeningEntity;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DepositScreeningEntityMapperTest {

  private final DepositScreeningEntityMapper mapper = new DepositScreeningEntityMapperImpl();

  @Test
  void shouldMapAScreeningToAnEntityUnderTheSameId() {
    // given
    var transaction = SOME_DEPOSIT_SCREENING.transaction();
    var expected = new DepositScreeningEntity();
    expected.setId(SOME_DEPOSIT_SCREENING.id());
    expected.setPublicId(SOME_DEPOSIT_SCREENING.publicId());
    expected.setExchangeId(SOME_DEPOSIT_SCREENING.exchangeId());
    expected.setReference(SOME_DEPOSIT_SCREENING.reference());
    expected.setAsset(transaction.asset());
    expected.setDepositAddress(transaction.depositAddress());
    expected.setTransactionHash(transaction.transactionHash());
    expected.setAmount(transaction.amount().value());
    expected.setResult(SOME_DEPOSIT_SCREENING.result());
    expected.setDecision(SOME_DEPOSIT_SCREENING.decision());
    expected.setScreenedAt(SOME_DEPOSIT_SCREENING.screenedAt());

    // when
    var actual = mapper.toEntity(SOME_DEPOSIT_SCREENING);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMapAnEntityBackToTheSameScreening() {
    // given
    var entity = mapper.toEntity(SOME_DEPOSIT_SCREENING);

    // when
    var actual = mapper.toDomain(entity);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SOME_DEPOSIT_SCREENING);
  }

  // The column has 18 decimals, so MySQL gives back trailing zeros that the amount never had.
  @ParameterizedTest
  @CsvSource({
    "250.125000000000000000, 250.125",
    "100.000000000000000000, 100",
    "0.000000000000000001, 0.000000000000000001"})
  void shouldGiveBackTheAmountWithOnlyTheDigitsItHas(String stored, String expected) {
    // given
    var asset = Asset.ETH;
    var entity = mapper.toEntity(depositScreeningBuilder()
      .transaction(new DepositTransaction("0xabc", "0x123", new CryptoAmount(new BigDecimal(expected), asset)))
      .build());
    entity.setAmount(new BigDecimal(stored));

    // when
    var actual = mapper.toDomain(entity).transaction().amount();

    // then
    assertThat(actual).isEqualTo(new CryptoAmount(new BigDecimal(expected), asset));
  }
}
