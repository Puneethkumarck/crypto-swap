package com.cryptoswap.exchange.infrastructure.client.compliance;

import static com.cryptoswap.compliance.api.model.ComplianceRecordFixtures.emptyComplianceRecord;
import static com.cryptoswap.exchange.test.fixtures.ComplianceServiceFixtures.complianceApiError;
import static com.cryptoswap.exchange.test.fixtures.ComplianceServiceFixtures.recordLackingAList;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.NOT_JSON;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.fullComplianceRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.compliance.api.model.ComplianceRecordFixtures;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.ComplianceRecordProvider;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

class ComplianceServiceRecordAdapterIntegrationTest extends FullContextIntegrationTest {

  private final ComplianceRecordProvider complianceRecords;

  @Autowired
  ComplianceServiceRecordAdapterIntegrationTest(ObjectMapper objectMapper,
    ComplianceRecordProvider complianceRecords) {
    super(objectMapper);
    this.complianceRecords = complianceRecords;
  }

  @Test
  void shouldAnswerTheRecordComplianceServiceHolds() {
    // given
    complianceService.stubComplianceRecord(SOME_EXCHANGE_ID,
      ComplianceRecordFixtures.fullComplianceRecord(SOME_EXCHANGE_ID));

    // when
    var actual = complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(fullComplianceRecord(SOME_EXCHANGE_ID));
  }

  @Test
  void shouldAnswerAKeepDecisionWithTheDepositItNames() {
    // given
    var reference = SOME_EXCHANGE_ID + ":Xab12cd34ef:SCREENING:1";
    var decidedAt = Instant.parse("2026-12-08T10:00:00Z");
    complianceService.stubComplianceRecord(SOME_EXCHANGE_ID, new ComplianceRecordResponse(SOME_EXCHANGE_ID, List.of(),
      List.of(), List.of(new ComplianceRecordResponse.ReviewDecision("keep-1",
        com.cryptoswap.compliance.api.model.ReviewOutcome.KEEP, "ops-alice", decidedAt, reference)),
      List.of()));

    // when
    var actual = complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID);

    // then
    assertThat(actual.reviewDecisions()).containsExactly(new ComplianceRecord.ReviewDecision("keep-1",
      com.cryptoswap.exchange.domain.exchange.model.compliance.ReviewOutcome.KEEP, "ops-alice", decidedAt,
      reference));
  }

  @Test
  void shouldAnswerAnEmptyRecord() {
    // given
    complianceService.stubComplianceRecord(SOME_EXCHANGE_ID, emptyComplianceRecord(SOME_EXCHANGE_ID));

    // when
    var actual = complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(new ComplianceRecord(SOME_EXCHANGE_ID, List.of(), List.of(), List.of(), List.of()));
  }

  @Test
  void shouldBeUnavailableWhenComplianceServiceFails() {
    // given
    complianceService.stubComplianceRecordError(SOME_EXCHANGE_ID, 500,
      complianceApiError("CSW-CMP-0500", "Internal Server Error"));

    // when / then
    assertThatThrownBy(() -> complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service answered 500");
  }

  @Test
  void shouldTryThreeTimesBeforeGivingUp() {
    // given
    complianceService.stubComplianceRecordError(SOME_EXCHANGE_ID, 500,
      complianceApiError("CSW-CMP-0500", "Internal Server Error"));

    // when
    var _ = catchThrowable(() -> complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID));

    // then
    assertThat(complianceService.complianceRecordReads(SOME_EXCHANGE_ID)).isEqualTo(3);
  }

  @ParameterizedTest
  @EnumSource(value = Fault.class, names = {"CONNECTION_RESET_BY_PEER", "MALFORMED_RESPONSE_CHUNK"})
  void shouldBeUnavailableWhenComplianceServiceGivesNoAnswer(Fault fault) {
    // given
    complianceService.stubComplianceRecordFault(SOME_EXCHANGE_ID, fault);

    // when / then
    assertThatThrownBy(() -> complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service gave no answer");
  }

  @Test
  void shouldFailWhenComplianceServiceRefusesTheRead() {
    // given
    complianceService.stubComplianceRecordError(SOME_EXCHANGE_ID, 404,
      complianceApiError("CSW-CMP-0003", "Not Found"));

    // when / then
    assertThatThrownBy(() -> complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("compliance-service refused the call with 404 CSW-CMP-0003");
  }

  @Test
  void shouldTryARefusedReadOnce() {
    // given
    complianceService.stubComplianceRecordError(SOME_EXCHANGE_ID, 404,
      complianceApiError("CSW-CMP-0003", "Not Found"));

    // when
    var _ = catchThrowable(() -> complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID));

    // then
    assertThat(complianceService.complianceRecordReads(SOME_EXCHANGE_ID)).isEqualTo(1);
  }

  @Test
  void shouldFailWhenTheRecordIsOfAnotherExchange() {
    // given
    complianceService.stubComplianceRecord(SOME_EXCHANGE_ID, emptyComplianceRecord(OTHER_EXCHANGE_ID));

    // when / then
    assertThatThrownBy(() -> complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("compliance-service gave an answer that cannot be used: the record of another Exchange");
  }

  @Test
  void shouldBeUnavailableWhenTheRecordLacksAList() {
    // given
    complianceService.stubComplianceRecordBody(SOME_EXCHANGE_ID, 200, recordLackingAList(SOME_EXCHANGE_ID));

    // when / then
    assertThatThrownBy(() -> complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service gave an answer that cannot be used: a record missing a field or with a bad "
        + "amount");
  }

  @Test
  void shouldBeUnavailableWhenTheAnswerIsNotJson() {
    // given
    complianceService.stubComplianceRecordBody(SOME_EXCHANGE_ID, 200, NOT_JSON);

    // when / then
    assertThatThrownBy(() -> complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service gave an answer that cannot be used: a 200 with a body that cannot be read");
  }

  @Test
  void shouldTryARecordLackingAListThreeTimes() {
    // given
    complianceService.stubComplianceRecordBody(SOME_EXCHANGE_ID, 200, recordLackingAList(SOME_EXCHANGE_ID));

    // when
    var _ = catchThrowable(() -> complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID));

    // then
    assertThat(complianceService.complianceRecordReads(SOME_EXCHANGE_ID)).isEqualTo(3);
  }

  @Test
  void shouldTryAnAnswerThatIsNotJsonThreeTimes() {
    // given
    complianceService.stubComplianceRecordBody(SOME_EXCHANGE_ID, 200, NOT_JSON);

    // when
    var _ = catchThrowable(() -> complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID));

    // then
    assertThat(complianceService.complianceRecordReads(SOME_EXCHANGE_ID)).isEqualTo(3);
  }
}
