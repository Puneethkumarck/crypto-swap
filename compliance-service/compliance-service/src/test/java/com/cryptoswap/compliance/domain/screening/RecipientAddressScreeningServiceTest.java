package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.addressScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.exceptions.ReusedScreeningReferenceException;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningSubject;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecipientAddressScreeningServiceTest {

  @Mock
  private ScreeningProvider screeningProvider;

  @Mock
  private AddressScreeningQueryHandler queryHandler;

  @Mock
  private AddressScreeningCommandHandler commandHandler;

  @InjectMocks
  private RecipientAddressScreeningService service;

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, REFUSE", "UNAVAILABLE, REFUSE"})
  void shouldRecordTheScreeningAndAnswerWithItsDecisionWhenNothingSettledIsOnRecord(ScreeningResult result,
    Decision decision) {
    // given
    given(queryHandler.findFirstSettled(SOME_SCREENING_REFERENCE)).willReturn(Optional.empty());
    given(screeningProvider.screenAddress(Asset.USDT, SOME_ETH_ADDRESS)).willReturn(result);
    given(commandHandler.record(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDT,
      SOME_ETH_ADDRESS, result))
      .willReturn(addressScreeningBuilder().result(result).decision(decision).build());

    // when
    var actual = service.screen(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDT,
      SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(decision);
    then(commandHandler).should().record(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID),
      Asset.USDT, SOME_ETH_ADDRESS,
      result);
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, HOLD"})
  void shouldAnswerWithTheRecordedDecisionWithoutScreeningAgain(ScreeningResult result, Decision recorded) {
    // given
    var earlier = addressScreeningBuilder().asset(Asset.BTC).result(result).decision(recorded)
      .screenedAt(SOME_SCREENED_AT.minusSeconds(60)).build();
    given(queryHandler.findFirstSettled(SOME_SCREENING_REFERENCE))
      .willReturn(Optional.of(earlier));

    // when
    var actual = service.screen(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.BTC,
      SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(recorded);
  }

  @Test
  void shouldNeitherScreenNorRecordWhenASettledResultIsOnRecord() {
    // given
    var earlier = addressScreeningBuilder().result(ScreeningResult.CLEAR).decision(Decision.PROCEED).build();
    given(queryHandler.findFirstSettled(SOME_SCREENING_REFERENCE))
      .willReturn(Optional.of(earlier));

    // when
    service.screen(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDT, SOME_ETH_ADDRESS);

    // then
    then(screeningProvider).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRecordNothingWhenTheProviderRefusesOurRequest() {
    // given
    var refused = ScreeningProviderClientException.refused(401, new IllegalStateException("401 Unauthorized"));
    given(queryHandler.findFirstSettled(SOME_SCREENING_REFERENCE)).willReturn(Optional.empty());
    given(screeningProvider.screenAddress(Asset.USDT, SOME_ETH_ADDRESS)).willThrow(refused);

    // when
    var thrown = catchThrowable(
      () -> service.screen(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDT,
        SOME_ETH_ADDRESS));

    // then
    assertThat(thrown).isSameAs(refused);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @ParameterizedTest
  @MethodSource("otherScreenings")
  void shouldRefuseAReferenceOnRecordForAnotherAddressWithoutScreening(ScreeningSubject subject, Asset asset,
    String address) {
    // given
    var earlier = addressScreeningBuilder().result(ScreeningResult.CLEAR).decision(Decision.PROCEED).build();
    given(queryHandler.findFirstSettled(SOME_SCREENING_REFERENCE)).willReturn(Optional.of(earlier));

    // when
    var thrown = catchThrowable(() -> service.screen(SOME_SCREENING_REFERENCE, subject, asset, address));

    // then
    assertThat(thrown).isInstanceOf(ReusedScreeningReferenceException.class)
      .hasMessage("Reference %s is on record for another address of Exchange %s, not this one of %s"
        .formatted(SOME_SCREENING_REFERENCE, SOME_EXCHANGE_ID, subject));
    then(screeningProvider).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  static Stream<Arguments> otherScreenings() {
    return Stream.of(
      Arguments.of(ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDT, SOME_ETH_ADDRESS.toUpperCase(Locale.ROOT)),
      Arguments.of(ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDT, SOME_ETH_ADDRESS + " "),
      Arguments.of(ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.ETH, SOME_ETH_ADDRESS),
      Arguments.of(ScreeningSubject.exchange(UUID.fromString("00000000-0000-0000-0000-000000000183")), Asset.USDT,
        SOME_ETH_ADDRESS),
      Arguments.of(ScreeningSubject.unassignedDeposit(SOME_EXCHANGE_ID), Asset.USDT, SOME_ETH_ADDRESS));
  }
}
