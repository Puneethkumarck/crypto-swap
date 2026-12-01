package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.addressScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecipientAddressScreeningServiceTest {

  private static final Clock CLOCK = Clock.fixed(SOME_SCREENED_AT, ZoneOffset.UTC);

  @Mock
  private ScreeningProvider screeningProvider;

  @Mock
  private ComplianceRecordRepository complianceRecordRepository;

  private RecipientAddressScreeningService service;

  @BeforeEach
  void setUp() {
    service = new RecipientAddressScreeningService(screeningProvider, complianceRecordRepository,
      CompliancePolicy.DEFAULT, CLOCK);
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, REFUSE", "UNAVAILABLE, REFUSE"})
  void shouldAnswerWithThePolicyDecisionWhenNothingSettledIsOnRecord(ScreeningResult result, Decision decision) {
    // given
    given(complianceRecordRepository.findFirstSettled(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS))
      .willReturn(Optional.empty());
    given(screeningProvider.screenAddress(Asset.USDT, SOME_ETH_ADDRESS)).willReturn(result);

    // when
    var actual = service.screen(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(decision);
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, REFUSE", "UNAVAILABLE, REFUSE"})
  void shouldRecordTheScreeningWhenNothingSettledIsOnRecord(ScreeningResult result, Decision decision) {
    // given
    given(complianceRecordRepository.findFirstSettled(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS))
      .willReturn(Optional.empty());
    given(screeningProvider.screenAddress(Asset.USDT, SOME_ETH_ADDRESS)).willReturn(result);
    var expected = addressScreeningBuilder().result(result).decision(decision).build();

    // when
    service.screen(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS);

    // then
    then(complianceRecordRepository).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id"));
  }

  @Test
  void shouldRecordTheScreeningAtTheTimeOfTheClock() {
    // given
    given(complianceRecordRepository.findFirstSettled(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS))
      .willReturn(Optional.empty());
    given(screeningProvider.screenAddress(Asset.USDT, SOME_ETH_ADDRESS)).willReturn(ScreeningResult.CLEAR);
    var saved = ArgumentCaptor.forClass(AddressScreening.class);
    var expected = addressScreeningBuilder().result(ScreeningResult.CLEAR).decision(Decision.PROCEED)
      .screenedAt(SOME_SCREENED_AT).build();

    // when
    service.screen(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS);

    // then
    then(complianceRecordRepository).should().save(saved.capture());
    assertThat(saved.getValue()).usingRecursiveComparison().ignoringFields("id").isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, HOLD"})
  void shouldAnswerWithTheRecordedDecisionWithoutScreeningAgain(ScreeningResult result, Decision recorded) {
    // given
    var earlier = addressScreeningBuilder().asset(Asset.BTC).result(result).decision(recorded)
      .screenedAt(SOME_SCREENED_AT.minusSeconds(60)).build();
    given(complianceRecordRepository.findFirstSettled(SOME_EXCHANGE_ID, Asset.BTC, SOME_ETH_ADDRESS))
      .willReturn(Optional.of(earlier));

    // when
    var actual = service.screen(SOME_EXCHANGE_ID, Asset.BTC, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(recorded);
  }

  @Test
  void shouldNeitherScreenNorRecordWhenASettledResultIsOnRecord() {
    // given
    var earlier = addressScreeningBuilder().result(ScreeningResult.CLEAR).decision(Decision.PROCEED).build();
    given(complianceRecordRepository.findFirstSettled(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS))
      .willReturn(Optional.of(earlier));

    // when
    service.screen(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS);

    // then
    then(screeningProvider).shouldHaveNoInteractions();
    then(complianceRecordRepository).should().findFirstSettled(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS);
    then(complianceRecordRepository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldRecordTheDecisionOfTheConfiguredPolicy() {
    // given
    var holdingService = new RecipientAddressScreeningService(screeningProvider, complianceRecordRepository,
      new CompliancePolicy(Decision.PROCEED, Decision.HOLD, Decision.REFUSE), CLOCK);
    given(complianceRecordRepository.findFirstSettled(SOME_EXCHANGE_ID, Asset.USDC, SOME_ETH_ADDRESS))
      .willReturn(Optional.empty());
    given(screeningProvider.screenAddress(Asset.USDC, SOME_ETH_ADDRESS)).willReturn(ScreeningResult.FLAGGED);
    var expected = addressScreeningBuilder().asset(Asset.USDC).decision(Decision.HOLD).build();

    // when
    holdingService.screen(SOME_EXCHANGE_ID, Asset.USDC, SOME_ETH_ADDRESS);

    // then
    then(complianceRecordRepository).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id"));
  }

  @Test
  void shouldRecordNothingWhenTheProviderRefusesOurRequest() {
    // given
    var refused = new ScreeningProviderClientException(401, new IllegalStateException("401 Unauthorized"));
    given(complianceRecordRepository.findFirstSettled(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS))
      .willReturn(Optional.empty());
    given(screeningProvider.screenAddress(Asset.USDT, SOME_ETH_ADDRESS)).willThrow(refused);

    // when
    var thrown = catchThrowable(() -> service.screen(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS));

    // then
    assertThat(thrown).isSameAs(refused);
    then(complianceRecordRepository).should().findFirstSettled(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS);
    then(complianceRecordRepository).shouldHaveNoMoreInteractions();
  }
}
