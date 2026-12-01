package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_SCREENING_REQUESTED;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_TRANSACTION;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.depositScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.compliance.api.model.DepositScreeningFixtures;
import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositScreeningServiceTest {

  private static final String REFERENCE = DepositScreeningFixtures.SOME_REFERENCE;

  @Mock
  private ScreeningProvider screeningProvider;

  @Mock
  private ComplianceRecordQueryHandler queryHandler;

  @Mock
  private DepositScreeningCommandHandler commandHandler;

  @InjectMocks
  private DepositScreeningService service;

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

  @Test
  void shouldChangeNothingWhenAReferenceOnRecordBelongsToAnotherExchange() {
    // given
    given(queryHandler.findDepositByReference(REFERENCE))
      .willReturn(Optional.of(depositScreeningBuilder().exchangeId(UUID.randomUUID()).build()));

    // when
    service.handle(SOME_DEPOSIT_SCREENING_REQUESTED);

    // then
    then(screeningProvider).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldSwallowTheDuplicateOfAnotherDeliveryThatRecordedFirst() {
    // given
    given(queryHandler.findDepositByReference(REFERENCE)).willReturn(Optional.empty());
    given(screeningProvider.screenDeposit(SOME_EXCHANGE_ID, SOME_DEPOSIT_TRANSACTION))
      .willReturn(ScreeningResult.CLEAR);
    given(commandHandler.record(SOME_DEPOSIT_SCREENING_REQUESTED, ScreeningResult.CLEAR))
      .willThrow(new DuplicateScreeningReferenceException(REFERENCE, new IllegalStateException("duplicate key")));

    // when
    var thrown = catchThrowable(() -> service.handle(SOME_DEPOSIT_SCREENING_REQUESTED));

    // then
    assertThat(thrown).isNull();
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
