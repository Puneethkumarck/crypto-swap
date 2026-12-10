package com.cryptoswap.exchange.application.controller.ops.mapper;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_TIME_IN_MICROS;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.DEPOSIT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETRY_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_POSTING_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETRY_KEY;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETURN_KEY;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.confirmingDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.DepositReturnResponse;
import com.cryptoswap.exchange.api.model.RetryUnassignedPostingRequest;
import com.cryptoswap.exchange.api.model.ReturnUnassignedDepositRequest;
import com.cryptoswap.exchange.api.model.UnassignedDepositResponse;
import com.cryptoswap.exchange.api.model.UnassignedDepositStatus;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositSummary;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;

class UnassignedDepositMapperTest {

  private static final CryptoAmountResponse DEPOSIT = new CryptoAmountResponse("0.01", Asset.BTC);

  private final UnassignedDepositMapper mapper = Mappers.getMapper(UnassignedDepositMapper.class);

  @Test
  void shouldMapADepositWithNoReturn() {
    // given
    var deposit = confirmingDeposit();
    var seenAt = SOME_DEPOSIT_TIME.truncatedTo(ChronoUnit.MICROS);
    var expected = new UnassignedDepositResponse(deposit.publicId(), SOME_TRANSFER_ID, UNASSIGNED_ADDRESS,
      SOME_TRANSACTION_HASH, DEPOSIT, 1, 2, UnassignedDepositStatus.CONFIRMING, seenAt, null, seenAt, null);

    // when
    var actual = mapper.toResponse(deposit);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMapAReturnedDepositWithItsReturn() {
    // given
    var deposit = returnPostingTriggered();
    var expected = new UnassignedDepositResponse(deposit.publicId(), SOME_TRANSFER_ID, UNASSIGNED_ADDRESS,
      SOME_TRANSACTION_HASH, DEPOSIT, 2, 2, UnassignedDepositStatus.RETURN_POSTING_TRIGGERED,
      SOME_DEPOSIT_TIME.truncatedTo(ChronoUnit.MICROS), null, SOME_DEPOSIT_TIME.truncatedTo(ChronoUnit.MICROS),
      new DepositReturnResponse(1, RETURN_ADDRESS, SOME_REASON, ALICE, new CryptoAmountResponse("0.00995", Asset.BTC),
        new CryptoAmountResponse("0.00005", Asset.BTC), RETURN_HASH, new CryptoAmountResponse("0.00004", Asset.BTC),
        null));

    // when
    var actual = mapper.toResponse(deposit);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldTakeTheStatusChangeTimeFromTheLatestEntry() {
    // when
    var actual = mapper.toResponse(returnTriggered());

    // then
    assertThat(actual.statusChangedAt()).isEqualTo(SOME_ACTION_TIME_IN_MICROS);
  }

  @Test
  void shouldMapAListedDeposit() {
    // given
    var returned = returnPostingTriggered();
    var summary = new UnassignedDepositSummary(returned.publicId(), SOME_TRANSFER_ID, UNASSIGNED_ADDRESS,
      SOME_TRANSACTION_HASH, DEPOSIT_AMOUNT, 2, 2, UnassignedDeposit.Status.RETURN_POSTING_TRIGGERED,
      SOME_DEPOSIT_TIME, null, SOME_ACTION_TIME_IN_MICROS, returned.depositReturn());

    // when
    var actual = mapper.toResponse(summary);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new UnassignedDepositResponse(returned.publicId(),
      SOME_TRANSFER_ID, UNASSIGNED_ADDRESS, SOME_TRANSACTION_HASH, DEPOSIT, 2, 2,
      UnassignedDepositStatus.RETURN_POSTING_TRIGGERED, SOME_DEPOSIT_TIME, null, SOME_ACTION_TIME_IN_MICROS,
      mapper.toResponse(returned.depositReturn())));
  }

  @ParameterizedTest
  @EnumSource(UnassignedDeposit.Status.class)
  void shouldMapEachStatusByItsName(UnassignedDeposit.Status status) {
    // when
    var actual = mapper.toStatus(status);

    // then
    assertThat(actual.name()).isEqualTo(status.name());
  }

  @Test
  void shouldTakeTheOperatorFromTheKeyThatAdmittedTheRequest() {
    // given
    var request = new ReturnUnassignedDepositRequest(RETURN_ADDRESS, SOME_REASON);

    // when
    var actual = mapper.toReturnOrder(SOME_RETURN_KEY, request, new Operator(ALICE));

    // then
    assertThat(actual).isEqualTo(SOME_RETURN_ORDER);
    assertThat(actual.operator()).isEqualTo(ALICE_USER);
  }

  @Test
  void shouldTakeTheRetrysOperatorFromTheKeyThatAdmittedTheRequest() {
    // given
    var request = new RetryUnassignedPostingRequest(RETRY_REASON);

    // when
    var actual = mapper.toPostingRetryOrder(SOME_RETRY_KEY, request, new Operator(ALICE));

    // then
    assertThat(actual).isEqualTo(SOME_POSTING_RETRY_ORDER);
  }
}
