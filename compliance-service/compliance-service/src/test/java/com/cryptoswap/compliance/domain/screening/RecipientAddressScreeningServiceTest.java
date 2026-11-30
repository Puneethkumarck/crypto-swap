package com.cryptoswap.compliance.domain.screening;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.compliance.domain.common.model.Asset;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecipientAddressScreeningServiceTest {

  private static final UUID EXCHANGE_ID = UUID.fromString("5b0c6a3e-8d0f-4f5e-9a51-2a8f6c3d7e10");
  private static final String ADDRESS = "0x94f1b9b64e2932f6a2db338f616844400cd58e8a";
  private static final Instant NOW = Instant.parse("2026-11-30T10:15:30Z");

  @Mock
  private ScreeningProvider screeningProvider;

  @Mock
  private ComplianceRecordRepository complianceRecordRepository;

  private RecipientAddressScreeningService service;

  @BeforeEach
  void setUp() {
    service = new RecipientAddressScreeningService(screeningProvider, complianceRecordRepository,
      CompliancePolicy.DEFAULT, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, REFUSE", "UNAVAILABLE, REFUSE"})
  void shouldDecideAndRecordAFirstScreening(ScreeningResult result, Decision decision) {
    // given
    given(complianceRecordRepository.findLatest(EXCHANGE_ID, Asset.USDT, ADDRESS)).willReturn(Optional.empty());
    given(screeningProvider.screenAddress(Asset.USDT, ADDRESS)).willReturn(result);
    var expectedRecord = new AddressScreening(EXCHANGE_ID, Asset.USDT, ADDRESS, result, decision, NOW);

    // when
    var actual = service.screen(EXCHANGE_ID, Asset.USDT, ADDRESS);

    // then
    assertThat(actual).isEqualTo(decision);
    then(complianceRecordRepository).should().save(expectedRecord);
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, HOLD"})
  void shouldReturnTheRecordedDecisionWithoutScreeningAgain(ScreeningResult result, Decision recorded) {
    // given
    var earlier = new AddressScreening(EXCHANGE_ID, Asset.BTC, ADDRESS, result, recorded,
      NOW.minusSeconds(60));
    given(complianceRecordRepository.findLatest(EXCHANGE_ID, Asset.BTC, ADDRESS)).willReturn(Optional.of(earlier));

    // when
    var actual = service.screen(EXCHANGE_ID, Asset.BTC, ADDRESS);

    // then
    assertThat(actual).isEqualTo(recorded);
    then(screeningProvider).shouldHaveNoInteractions();
    then(complianceRecordRepository).should().findLatest(EXCHANGE_ID, Asset.BTC, ADDRESS);
    then(complianceRecordRepository).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldScreenAgainWhenTheVendorWasUnavailable() {
    // given
    var earlier = new AddressScreening(EXCHANGE_ID, Asset.ETH, ADDRESS, ScreeningResult.UNAVAILABLE,
      Decision.REFUSE, NOW.minusSeconds(60));
    given(complianceRecordRepository.findLatest(EXCHANGE_ID, Asset.ETH, ADDRESS)).willReturn(Optional.of(earlier));
    given(screeningProvider.screenAddress(Asset.ETH, ADDRESS)).willReturn(ScreeningResult.CLEAR);
    var expectedRecord = new AddressScreening(EXCHANGE_ID, Asset.ETH, ADDRESS, ScreeningResult.CLEAR,
      Decision.PROCEED, NOW);

    // when
    var actual = service.screen(EXCHANGE_ID, Asset.ETH, ADDRESS);

    // then
    assertThat(actual).isEqualTo(Decision.PROCEED);
    then(complianceRecordRepository).should().save(expectedRecord);
  }

  @Test
  void shouldDecideWithTheConfiguredPolicy() {
    // given
    var holdingService = new RecipientAddressScreeningService(screeningProvider, complianceRecordRepository,
      new CompliancePolicy(Decision.PROCEED, Decision.HOLD, Decision.REFUSE), Clock.fixed(NOW, ZoneOffset.UTC));
    given(complianceRecordRepository.findLatest(EXCHANGE_ID, Asset.USDC, ADDRESS)).willReturn(Optional.empty());
    given(screeningProvider.screenAddress(Asset.USDC, ADDRESS)).willReturn(ScreeningResult.FLAGGED);
    var expectedRecord = new AddressScreening(EXCHANGE_ID, Asset.USDC, ADDRESS, ScreeningResult.FLAGGED,
      Decision.HOLD, NOW);

    // when
    var actual = holdingService.screen(EXCHANGE_ID, Asset.USDC, ADDRESS);

    // then
    assertThat(actual).isEqualTo(Decision.HOLD);
    then(complianceRecordRepository).should().save(expectedRecord);
  }
}
