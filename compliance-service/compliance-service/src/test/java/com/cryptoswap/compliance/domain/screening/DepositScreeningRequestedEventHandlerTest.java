package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_SCREENING_REQUESTED;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_TRANSACTION;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.depositScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.compliance.api.model.DepositScreeningFixtures;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.common.model.CryptoAmount;
import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.exceptions.ReusedScreeningReferenceException;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositScreeningRequestedEventHandlerTest {

  private static final String REFERENCE = DepositScreeningFixtures.SOME_REFERENCE;

  @Mock
  private ScreeningProvider screeningProvider;

  @Mock
  private ComplianceRecordQueryHandler queryHandler;

  @Mock
  private DepositScreeningCommandHandler commandHandler;

  @InjectMocks
  private DepositScreeningRequestedEventHandler service;

  @ParameterizedTest
  @EnumSource(ScreeningResult.class)
  void shouldScreenAndRecordARequestWhoseReferenceIsNotOnRecord(ScreeningResult result) {
    // given
    given(queryHandler.findDepositByReference(REFERENCE)).willReturn(Optional.empty());
    given(screeningProvider.screenDeposit(SOME_EXCHANGE_ID, SOME_DEPOSIT_TRANSACTION)).willReturn(result);
    given(commandHandler.record(SOME_DEPOSIT_SCREENING_REQUESTED, result))
      .willReturn(depositScreeningBuilder().result(result).build());

    // when
    service.handle(SOME_DEPOSIT_SCREENING_REQUESTED);

    // then
    then(commandHandler).should().record(SOME_DEPOSIT_SCREENING_REQUESTED, result);
  }

  @ParameterizedTest
  @EnumSource(ScreeningResult.class)
  void shouldNeitherScreenNorRecordAReferenceOnRecordWhateverItsResult(ScreeningResult result) {
    // given
    given(queryHandler.findDepositByReference(REFERENCE))
      .willReturn(Optional.of(depositScreeningBuilder().result(result).decision(Decision.HOLD).build()));

    // when
    service.handle(SOME_DEPOSIT_SCREENING_REQUESTED);

    // then
    then(screeningProvider).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  // Another deposit under a known reference means the caller reused it: refused, so it is dead-lettered.
  @ParameterizedTest
  @MethodSource("otherDeposits")
  void shouldRefuseAReferenceOnRecordForAnotherDeposit(DepositScreening onRecord) {
    // given
    given(queryHandler.findDepositByReference(REFERENCE)).willReturn(Optional.of(onRecord));

    // when / then
    assertThatThrownBy(() -> service.handle(SOME_DEPOSIT_SCREENING_REQUESTED))
      .isInstanceOf(ReusedScreeningReferenceException.class)
      .hasMessageStartingWith("Reference " + REFERENCE + " is on record for Exchange " + onRecord.exchangeId());
    then(screeningProvider).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  static Stream<DepositScreening> otherDeposits() {
    var deposit = SOME_DEPOSIT_TRANSACTION;
    return Stream.of(
      depositScreeningBuilder().exchangeId(UUID.randomUUID()).build(),
      depositScreeningBuilder()
        .transaction(new DepositTransaction("0xother", deposit.transactionHash(), deposit.amount())).build(),
      depositScreeningBuilder()
        .transaction(new DepositTransaction(deposit.depositAddress(), "0xother", deposit.amount())).build(),
      depositScreeningBuilder().transaction(new DepositTransaction(deposit.depositAddress(),
        deposit.transactionHash(), new CryptoAmount(new BigDecimal("250.126"), deposit.asset()))).build(),
      depositScreeningBuilder().transaction(new DepositTransaction(deposit.depositAddress(),
        deposit.transactionHash(), new CryptoAmount(deposit.amount().value(), Asset.USDC)))
        .build());
  }

  // The same deposit delivered again, its amount written with another scale: nothing changes, nothing is refused.
  @Test
  void shouldChangeNothingWhenTheSameDepositIsDeliveredAgain() {
    // given
    var deposit = SOME_DEPOSIT_TRANSACTION;
    var sameDeposit = new DepositTransaction(deposit.depositAddress(), deposit.transactionHash(),
      new CryptoAmount(new BigDecimal("250.125000"), deposit.asset()));
    given(queryHandler.findDepositByReference(REFERENCE))
      .willReturn(Optional.of(depositScreeningBuilder().transaction(sameDeposit).build()));

    // when
    service.handle(SOME_DEPOSIT_SCREENING_REQUESTED);

    // then
    then(screeningProvider).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldChangeNothingWhenAnotherDeliveryOfTheSameDepositRecordedFirst() {
    // given
    given(queryHandler.findDepositByReference(REFERENCE))
      .willReturn(Optional.empty())
      .willReturn(Optional.of(depositScreeningBuilder().build()));
    given(screeningProvider.screenDeposit(SOME_EXCHANGE_ID, SOME_DEPOSIT_TRANSACTION))
      .willReturn(ScreeningResult.CLEAR);
    given(commandHandler.record(SOME_DEPOSIT_SCREENING_REQUESTED, ScreeningResult.CLEAR))
      .willThrow(DuplicateScreeningReferenceException.onRecord(REFERENCE, new IllegalStateException("duplicate key")));

    // when
    service.handle(SOME_DEPOSIT_SCREENING_REQUESTED);

    // then
    then(commandHandler).should().record(SOME_DEPOSIT_SCREENING_REQUESTED, ScreeningResult.CLEAR);
  }

  @Test
  void shouldRefuseTheRequestWhenAnotherDepositWonTheReference() {
    // given
    given(queryHandler.findDepositByReference(REFERENCE))
      .willReturn(Optional.empty())
      .willReturn(Optional.of(depositScreeningBuilder().exchangeId(UUID.randomUUID()).build()));
    given(screeningProvider.screenDeposit(SOME_EXCHANGE_ID, SOME_DEPOSIT_TRANSACTION))
      .willReturn(ScreeningResult.CLEAR);
    given(commandHandler.record(SOME_DEPOSIT_SCREENING_REQUESTED, ScreeningResult.CLEAR))
      .willThrow(DuplicateScreeningReferenceException.onRecord(REFERENCE, new IllegalStateException("duplicate key")));

    // when / then
    assertThatThrownBy(() -> service.handle(SOME_DEPOSIT_SCREENING_REQUESTED))
      .isInstanceOf(ReusedScreeningReferenceException.class);
  }

  @Test
  void shouldRecordNothingWhenTheProviderRefusesOurRequest() {
    // given
    var refused = ScreeningProviderClientException.refused(401, new IllegalStateException("401 Unauthorized"));
    given(queryHandler.findDepositByReference(REFERENCE)).willReturn(Optional.empty());
    given(screeningProvider.screenDeposit(SOME_EXCHANGE_ID, SOME_DEPOSIT_TRANSACTION)).willThrow(refused);

    // when
    var thrown = catchThrowable(() -> service.handle(SOME_DEPOSIT_SCREENING_REQUESTED));

    // then
    assertThat(thrown).isSameAs(refused);
    then(commandHandler).shouldHaveNoInteractions();
  }
}
