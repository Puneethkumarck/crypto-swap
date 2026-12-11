package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.LIST_ALL_EXCHANGES;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_EXCHANGE_SUMMARY;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTINGS_QUERY;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_PAGE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.fullComplianceRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummaryPage;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeQueryHandlerTest {

  private static final ExchangeSummaryPage SOME_SUMMARY_PAGE = new ExchangeSummaryPage(List.of(SOME_EXCHANGE_SUMMARY),
    0, 20, 1);

  @Mock
  private ExchangeRepository exchanges;

  @Mock
  private PostingProvider postings;

  @Mock
  private ComplianceRecordProvider complianceRecords;

  @InjectMocks
  private ExchangeQueryHandler handler;

  @Test
  void shouldAnswerTheExchange() {
    // given
    var exchange = createdExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));

    // when
    var actual = handler.get(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldThrowWhenNoExchangeHasTheId() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handler.get(SOME_EXCHANGE_ID))
      .isInstanceOf(ExchangeNotFoundException.class)
      .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
  }

  @Test
  void shouldSearchEveryStageWhenNoStatusIsGiven() {
    // given
    given(exchanges.search(LIST_ALL_EXCHANGES, null)).willReturn(SOME_SUMMARY_PAGE);

    // when
    var actual = handler.search(LIST_ALL_EXCHANGES);

    // then
    assertThat(actual).isEqualTo(SOME_SUMMARY_PAGE);
  }

  @Test
  void shouldSearchTheStagesThatMapToTheStatus() {
    // given
    var query = new ListExchangesQuery(null, Exchange.Status.CONFIRMING, null, null, 0, 20);
    var confirming = Set.of(Exchange.Stage.DEPOSIT_CONFIRMING, Exchange.Stage.DEPOSIT_CONFIRMED,
      Exchange.Stage.DEPOSIT_POSTING_TRIGGERED, Exchange.Stage.DEPOSIT_POSTING_COMPLETED,
      Exchange.Stage.DEPOSIT_POSTING_FAILED, Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED,
      Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.DEPOSIT_SCREENING_FAILED);
    given(exchanges.search(query, new StatusFilter(confirming, false))).willReturn(SOME_SUMMARY_PAGE);

    // when
    var actual = handler.search(query);

    // then
    assertThat(actual).isEqualTo(SOME_SUMMARY_PAGE);
  }

  @Test
  void shouldSearchVerifyingByItsStagesAndOpenExtraDeposits() {
    // given
    var query = new ListExchangesQuery(null, Exchange.Status.VERIFYING, null, null, 0, 20);
    var verifying = Arrays.stream(Exchange.Stage.values())
      .filter(stage -> stage.status() == Exchange.Status.VERIFYING).collect(Collectors.toSet());
    given(exchanges.search(query, new StatusFilter(verifying, true))).willReturn(SOME_SUMMARY_PAGE);

    // when
    var actual = handler.search(query);

    // then
    assertThat(actual).isEqualTo(SOME_SUMMARY_PAGE);
  }

  @Test
  void shouldSearchAwaitingApprovalByItsStage() {
    // given
    var query = new ListExchangesQuery(null, Exchange.Status.AWAITING_APPROVAL, null, null, 2, 10);
    given(exchanges.search(query, new StatusFilter(Set.of(Exchange.Stage.AWAITING_APPROVAL), false)))
      .willReturn(SOME_SUMMARY_PAGE);

    // when
    var actual = handler.search(query);

    // then
    assertThat(actual).isEqualTo(SOME_SUMMARY_PAGE);
  }

  @Test
  void shouldReadThePostingsOfAKnownExchange() {
    // given
    given(exchanges.existsByPublicId(SOME_EXCHANGE_ID)).willReturn(true);
    given(postings.postingsOf(SOME_POSTINGS_QUERY)).willReturn(SOME_POSTING_PAGE);

    // when
    var actual = handler.postingsOf(SOME_POSTINGS_QUERY);

    // then
    assertThat(actual).isEqualTo(SOME_POSTING_PAGE);
  }

  @Test
  void shouldRefuseThePostingsOfAnUnknownExchange() {
    // given
    given(exchanges.existsByPublicId(SOME_EXCHANGE_ID)).willReturn(false);

    // when / then
    assertThatThrownBy(() -> handler.postingsOf(SOME_POSTINGS_QUERY))
      .isInstanceOf(ExchangeNotFoundException.class)
      .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
  }

  @Test
  void shouldNotAskTheLedgerAboutAnUnknownExchange() {
    // given
    given(exchanges.existsByPublicId(SOME_EXCHANGE_ID)).willReturn(false);

    // when
    var _ = catchThrowable(() -> handler.postingsOf(SOME_POSTINGS_QUERY));

    // then
    then(postings).shouldHaveNoInteractions();
  }

  @Test
  void shouldReadTheComplianceRecordOfAKnownExchange() {
    // given
    var record = fullComplianceRecord(SOME_EXCHANGE_ID);
    given(exchanges.existsByPublicId(SOME_EXCHANGE_ID)).willReturn(true);
    given(complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID)).willReturn(record);

    // when
    var actual = handler.complianceRecordOf(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(record);
  }

  @Test
  void shouldRefuseTheComplianceRecordOfAnUnknownExchange() {
    // given
    given(exchanges.existsByPublicId(SOME_EXCHANGE_ID)).willReturn(false);

    // when / then
    assertThatThrownBy(() -> handler.complianceRecordOf(SOME_EXCHANGE_ID))
      .isInstanceOf(ExchangeNotFoundException.class)
      .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
  }

  @Test
  void shouldNotAskComplianceServiceAboutAnUnknownExchange() {
    // given
    given(exchanges.existsByPublicId(SOME_EXCHANGE_ID)).willReturn(false);

    // when
    var _ = catchThrowable(() -> handler.complianceRecordOf(SOME_EXCHANGE_ID));

    // then
    then(complianceRecords).shouldHaveNoInteractions();
  }

}
