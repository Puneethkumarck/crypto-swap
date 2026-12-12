package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.addressScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.compliance.domain.EventPublisher;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningPolicy;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningSubject;
import com.cryptoswap.compliance.domain.screening.model.events.AddressScreenedEvent;
import com.cryptoswap.compliance.domain.screening.model.events.AddressScreeningRequestedEvent;
import java.time.Clock;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AddressScreeningCommandHandlerTest {

  private static final Clock CLOCK = Clock.fixed(SOME_SCREENED_AT, ZoneOffset.UTC);

  @Mock
  private ComplianceRecordRepository complianceRecordRepository;

  @Mock
  private EventPublisher<AddressScreenedEvent> eventPublisher;

  private AddressScreeningCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new AddressScreeningCommandHandler(complianceRecordRepository, CompliancePolicy.DEFAULT, eventPublisher,
      CLOCK);
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, REFUSE", "UNAVAILABLE, REFUSE"})
  void shouldRecordTheResultWithThePolicyDecisionAtTheTimeOfTheClock(ScreeningResult result, Decision decision) {
    // given
    var saved = ArgumentCaptor.forClass(AddressScreening.class);
    given(complianceRecordRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
    var expected = addressScreeningBuilder().result(result).decision(decision).screenedAt(SOME_SCREENED_AT).build();

    // when
    handler.record(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDT, SOME_ETH_ADDRESS,
      result);

    // then
    then(complianceRecordRepository).should().save(saved.capture());
    assertThat(saved.getValue()).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(expected);
  }

  @Test
  void shouldRecordTheDecisionOfTheConfiguredPolicy() {
    // given
    var holding = new AddressScreeningCommandHandler(complianceRecordRepository,
      new CompliancePolicy(new ScreeningPolicy(Decision.PROCEED, Decision.HOLD, Decision.REFUSE),
        CompliancePolicy.DEPOSIT_DEFAULT),
      eventPublisher, CLOCK);
    given(complianceRecordRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
    var expected = addressScreeningBuilder().asset(Asset.USDC).result(ScreeningResult.FLAGGED)
      .decision(Decision.HOLD).build();

    // when
    var actual = holding.record(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDC,
      SOME_ETH_ADDRESS,
      ScreeningResult.FLAGGED);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(expected);
  }

  @Test
  void shouldReturnTheEntryAsSaved() {
    // given
    var stored = addressScreeningBuilder().build();
    given(complianceRecordRepository.save(any())).willReturn(stored);

    // when
    var actual = handler.record(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDT,
      SOME_ETH_ADDRESS,
      ScreeningResult.FLAGGED);

    // then
    assertThat(actual).isSameAs(stored);
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, REFUSE", "UNAVAILABLE, REFUSE"})
  void shouldRecordARequestedScreeningWithThePolicyDecision(ScreeningResult result, Decision decision) {
    // given
    var saved = ArgumentCaptor.forClass(AddressScreening.class);
    given(complianceRecordRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
    var expected = addressScreeningBuilder().result(result).decision(decision).screenedAt(SOME_SCREENED_AT).build();

    // when
    handler.recordAndPublish(requested(), result);

    // then
    then(complianceRecordRepository).should().save(saved.capture());
    assertThat(saved.getValue()).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, REFUSE", "UNAVAILABLE, REFUSE"})
  void shouldPublishTheDecisionOfARequestedScreening(ScreeningResult result, Decision decision) {
    // given
    given(complianceRecordRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.recordAndPublish(requested(), result);

    // then
    then(eventPublisher).should().publish(new AddressScreenedEvent(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE,
      decision));
  }

  private static AddressScreeningRequestedEvent requested() {
    return new AddressScreeningRequestedEvent(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, Asset.USDT,
      SOME_ETH_ADDRESS);
  }
}
