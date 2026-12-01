package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_SCREENING_REQUESTED;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.depositScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.compliance.api.model.DepositScreeningFixtures;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures;
import com.cryptoswap.compliance.domain.EventPublisher;
import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningPolicy;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreened;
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
class DepositScreeningCommandHandlerTest {

  private static final Clock CLOCK = Clock.fixed(SOME_SCREENED_AT, ZoneOffset.UTC);

  @Mock
  private ComplianceRecordRepository complianceRecordRepository;

  @Mock
  private EventPublisher<DepositScreened> eventPublisher;

  private DepositScreeningCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new DepositScreeningCommandHandler(complianceRecordRepository, CompliancePolicy.DEFAULT,
      eventPublisher, CLOCK);
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, HOLD", "UNAVAILABLE, HOLD"})
  void shouldRecordTheResultWithTheDepositDecisionAtTheTimeOfTheClock(ScreeningResult result, Decision decision) {
    // given
    var saved = ArgumentCaptor.forClass(DepositScreening.class);
    given(complianceRecordRepository.saveDeposit(any())).willAnswer(invocation -> invocation.getArgument(0));
    var expected = depositScreeningBuilder().result(result).decision(decision).screenedAt(SOME_SCREENED_AT).build();

    // when
    handler.record(SOME_DEPOSIT_SCREENING_REQUESTED, result);

    // then
    then(complianceRecordRepository).should().saveDeposit(saved.capture());
    assertThat(saved.getValue()).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"CLEAR, PROCEED", "FLAGGED, HOLD", "UNAVAILABLE, HOLD"})
  void shouldPublishTheDecisionUnderTheExchangeAndReference(ScreeningResult result, Decision decision) {
    // given
    given(complianceRecordRepository.saveDeposit(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    handler.record(SOME_DEPOSIT_SCREENING_REQUESTED, result);

    // then
    then(eventPublisher).should().publish(new DepositScreened(RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID,
      DepositScreeningFixtures.SOME_REFERENCE, decision));
  }

  @Test
  void shouldApplyTheConfiguredDepositRulesOnly() {
    // given
    var refusing = new DepositScreeningCommandHandler(complianceRecordRepository,
      new CompliancePolicy(new ScreeningPolicy(Decision.PROCEED, Decision.HOLD, Decision.HOLD),
        new ScreeningPolicy(Decision.PROCEED, Decision.REFUSE, Decision.HOLD)),
      eventPublisher, CLOCK);
    given(complianceRecordRepository.saveDeposit(any())).willAnswer(invocation -> invocation.getArgument(0));

    // when
    var actual = refusing.record(SOME_DEPOSIT_SCREENING_REQUESTED, ScreeningResult.FLAGGED);

    // then
    assertThat(actual.decision()).isEqualTo(Decision.REFUSE);
  }

  @Test
  void shouldPublishNothingWhenTheReferenceIsAlreadyOnRecord() {
    // given
    var duplicate = new DuplicateScreeningReferenceException(DepositScreeningFixtures.SOME_REFERENCE,
      new IllegalStateException("duplicate key"));
    given(complianceRecordRepository.saveDeposit(any())).willThrow(duplicate);

    // when
    var thrown = catchThrowable(() -> handler.record(SOME_DEPOSIT_SCREENING_REQUESTED, ScreeningResult.CLEAR));

    // then
    assertThat(thrown).isSameAs(duplicate);
    then(eventPublisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldReturnTheEntryAsSaved() {
    // given
    var stored = depositScreeningBuilder().build();
    given(complianceRecordRepository.saveDeposit(any())).willReturn(stored);

    // when
    var actual = handler.record(SOME_DEPOSIT_SCREENING_REQUESTED, ScreeningResult.FLAGGED);

    // then
    assertThat(actual).isSameAs(stored);
  }
}
