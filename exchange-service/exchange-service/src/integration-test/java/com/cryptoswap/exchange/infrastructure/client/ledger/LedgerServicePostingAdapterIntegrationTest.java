package com.cryptoswap.exchange.infrastructure.client.ledger;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.NOT_JSON;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.SOME_POSTINGS_READ;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.ledgerApiError;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.postingsLackingAField;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.somePostingPage;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTINGS_QUERY;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_PAGE;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingPage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.PostingProvider;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingPage;
import com.cryptoswap.exchange.domain.exchange.model.query.ListPostingsQuery;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.stubs.ledger.PostingsQuery;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

class LedgerServicePostingAdapterIntegrationTest extends FullContextIntegrationTest {

  private final PostingProvider postings;

  @Autowired
  LedgerServicePostingAdapterIntegrationTest(ObjectMapper objectMapper, PostingProvider postings) {
    super(objectMapper);
    this.postings = postings;
  }

  @Test
  void shouldAnswerThePostingsLedgerServiceHolds() {
    // given
    ledgerService.stubPostings(SOME_POSTINGS_READ, somePostingPage(SOME_EXCHANGE_ID));

    // when
    var actual = postings.postingsOf(SOME_POSTINGS_QUERY);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SOME_POSTING_PAGE);
  }

  @Test
  void shouldAskForThePageItWasGiven() {
    // given
    ledgerService.stubPostings(new PostingsQuery(SOME_EXCHANGE_ID, 1, 5), postingPage(List.of(), 1, 5, 2));

    // when
    var actual = postings.postingsOf(new ListPostingsQuery(SOME_EXCHANGE_ID, 1, 5));

    // then
    assertThat(actual).isEqualTo(new PostingPage(List.of(), 1, 5, 2));
  }

  @ParameterizedTest
  @ValueSource(ints = {500, 503})
  void shouldBeUnavailableWhenLedgerServiceFails(int status) {
    // given
    ledgerService.stubPostingsError(SOME_POSTINGS_READ, status, ledgerApiError("CSW-LED-0500", "Server Error"));

    // when / then
    assertThatThrownBy(() -> postings.postingsOf(SOME_POSTINGS_QUERY))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("ledger-service answered " + status);
  }

  @Test
  void shouldTryThreeTimesBeforeGivingUp() {
    // given
    ledgerService.stubPostingsError(SOME_POSTINGS_READ, 503, ledgerApiError("CSW-LED-0503", "Service Unavailable"));

    // when
    var _ = catchThrowable(() -> postings.postingsOf(SOME_POSTINGS_QUERY));

    // then
    assertThat(ledgerService.postingReads(SOME_POSTINGS_READ)).isEqualTo(3);
  }

  @Test
  void shouldAnswerWhenLedgerServiceRecoversAfterOneFailure() {
    // given
    ledgerService.stubPostingsFailingOnce(SOME_POSTINGS_READ, 503, somePostingPage(SOME_EXCHANGE_ID));

    // when
    var actual = postings.postingsOf(SOME_POSTINGS_QUERY);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SOME_POSTING_PAGE);
  }

  @ParameterizedTest
  @EnumSource(value = Fault.class, names = {"CONNECTION_RESET_BY_PEER", "MALFORMED_RESPONSE_CHUNK"})
  void shouldBeUnavailableWhenLedgerServiceGivesNoAnswer(Fault fault) {
    // given
    ledgerService.stubPostingsFault(SOME_POSTINGS_READ, fault);

    // when / then
    assertThatThrownBy(() -> postings.postingsOf(SOME_POSTINGS_QUERY))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("ledger-service gave no answer");
  }

  @Test
  void shouldFailWhenLedgerServiceRefusesTheRead() {
    // given
    ledgerService.stubPostingsError(SOME_POSTINGS_READ, 400, ledgerApiError("CSW-LED-0001", "Bad Request"));

    // when / then
    assertThatThrownBy(() -> postings.postingsOf(SOME_POSTINGS_QUERY))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("ledger-service refused the call with 400 CSW-LED-0001");
  }

  @Test
  void shouldTryARefusedReadOnce() {
    // given
    ledgerService.stubPostingsError(SOME_POSTINGS_READ, 400, ledgerApiError("CSW-LED-0001", "Bad Request"));

    // when
    var _ = catchThrowable(() -> postings.postingsOf(SOME_POSTINGS_QUERY));

    // then
    assertThat(ledgerService.postingReads(SOME_POSTINGS_READ)).isEqualTo(1);
  }

  @Test
  void shouldFailWhenAPostingIsOfAnotherExchange() {
    // given
    ledgerService.stubPostings(SOME_POSTINGS_READ, somePostingPage(OTHER_EXCHANGE_ID));

    // when / then
    assertThatThrownBy(() -> postings.postingsOf(SOME_POSTINGS_QUERY))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("ledger-service gave an answer that cannot be used: a Posting of another Exchange");
  }

  // ADR-0019: an answer that cannot be used is ledger-service being unavailable, so it is retried, then 503.
  @Test
  void shouldBeUnavailableWhenAPostingLacksAField() {
    // given
    ledgerService.stubPostingsBody(SOME_POSTINGS_READ, 200, postingsLackingAField(SOME_EXCHANGE_ID));

    // when / then
    assertThatThrownBy(() -> postings.postingsOf(SOME_POSTINGS_QUERY))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("ledger-service gave an answer that cannot be used: a Posting missing a field or with a bad amount");
  }

  @Test
  void shouldBeUnavailableWhenTheAnswerIsNotJson() {
    // given
    ledgerService.stubPostingsBody(SOME_POSTINGS_READ, 200, NOT_JSON);

    // when / then
    assertThatThrownBy(() -> postings.postingsOf(SOME_POSTINGS_QUERY))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("ledger-service gave an answer that cannot be used: a 200 with a body that cannot be read");
  }

  @Test
  void shouldTryAnAnswerLackingAFieldThreeTimes() {
    // given
    ledgerService.stubPostingsBody(SOME_POSTINGS_READ, 200, postingsLackingAField(SOME_EXCHANGE_ID));

    // when
    var _ = catchThrowable(() -> postings.postingsOf(SOME_POSTINGS_QUERY));

    // then
    assertThat(ledgerService.postingReads(SOME_POSTINGS_READ)).isEqualTo(3);
  }

  @Test
  void shouldTryAnAnswerThatIsNotJsonThreeTimes() {
    // given
    ledgerService.stubPostingsBody(SOME_POSTINGS_READ, 200, NOT_JSON);

    // when
    var _ = catchThrowable(() -> postings.postingsOf(SOME_POSTINGS_QUERY));

    // then
    assertThat(ledgerService.postingReads(SOME_POSTINGS_READ)).isEqualTo(3);
  }
}
