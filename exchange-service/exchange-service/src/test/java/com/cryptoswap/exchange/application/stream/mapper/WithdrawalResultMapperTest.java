package com.cryptoswap.exchange.application.stream.mapper;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.FAILED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.completedWithdrawal;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.failedWithdrawal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exchange.model.events.PayoutSettled;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;

class WithdrawalResultMapperTest {

  private static final WithdrawalSettledEvent COMPLETED = completedWithdrawal(SOME_EXCHANGE_ID, "8.07470021",
    "0.0004");

  private final WithdrawalResultMapper mapper = Mappers.getMapper(WithdrawalResultMapper.class);

  @Test
  void shouldMapACompletedResultToTheDomain() {
    // when
    var actual = mapper.toDomain(COMPLETED);

    // then
    assertThat(actual).isEqualTo(new PayoutSettled(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, COMPLETED_PAYOUT));
  }

  @Test
  void shouldMapAFailedResultWithItsReason() {
    // when
    var actual = mapper.toDomain(failedWithdrawal(SOME_EXCHANGE_ID, "8.07470021"));

    // then
    assertThat(actual).isEqualTo(new PayoutSettled(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, FAILED_PAYOUT));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("missingParts")
  void shouldRefuseAResultWithAPartMissing(String missing, WithdrawalSettledEvent result, String message) {
    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(NullPointerException.class)
      .hasMessage(message);
  }

  static Stream<Arguments> missingParts() {
    return Stream.of(
      Arguments.of("exchangeId", with(null, COMPLETED.idempotencyReference(), COMPLETED.amount(),
        COMPLETED.transactionHash(), COMPLETED.fee()), "A withdrawal result has no Exchange ID"),
      Arguments.of("reference", with(SOME_EXCHANGE_ID, null, COMPLETED.amount(), COMPLETED.transactionHash(),
        COMPLETED.fee()), "A withdrawal result has no reference"),
      Arguments.of("amount", with(SOME_EXCHANGE_ID, COMPLETED.idempotencyReference(), null,
        COMPLETED.transactionHash(), COMPLETED.fee()), "A withdrawal result has no amount"),
      Arguments.of("transactionHash", with(SOME_EXCHANGE_ID, COMPLETED.idempotencyReference(), COMPLETED.amount(),
        null, COMPLETED.fee()), "A completed withdrawal result has no transaction hash"),
      Arguments.of("fee", with(SOME_EXCHANGE_ID, COMPLETED.idempotencyReference(), COMPLETED.amount(),
        COMPLETED.transactionHash(), null), "A withdrawal result has no fee"));
  }

  @Test
  void shouldRefuseAFeeInAnotherAsset() {
    // given
    var result = with(SOME_EXCHANGE_ID, COMPLETED.idempotencyReference(), COMPLETED.amount(),
      COMPLETED.transactionHash(), new CryptoAmountResponse("0.0001", Asset.BTC));

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(result))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A payout's fee is in its Asset ETH, got 0.0001 BTC");
  }

  // A failed or pending result leaves its hash and fee out, so the test builds one with nulls.
  @SuppressWarnings("NullAway")
  private static WithdrawalSettledEvent with(java.util.UUID exchangeId, String reference, CryptoAmountResponse amount,
    String transactionHash, CryptoAmountResponse fee) {
    return new WithdrawalSettledEvent(COMPLETED.withdrawalId(), exchangeId, reference, amount, COMPLETED.address(),
      COMPLETED.outcome(), COMPLETED.venueWithdrawalReference(), transactionHash, fee, null, COMPLETED.settledAt());
  }
}
