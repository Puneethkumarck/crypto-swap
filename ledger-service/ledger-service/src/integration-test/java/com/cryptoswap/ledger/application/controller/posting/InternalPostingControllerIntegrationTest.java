package com.cryptoswap.ledger.application.controller.posting;

import static com.cryptoswap.ledger.test.fixtures.PostingFixtures.postingRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import com.cryptoswap.ledger.api.model.PostingResponse;
import com.cryptoswap.ledger.api.model.Side;
import com.cryptoswap.ledger.application.controller.ErrorCodes;
import com.cryptoswap.ledger.domain.posting.PostingRepository;
import com.cryptoswap.ledger.domain.posting.model.core.Posting;
import com.cryptoswap.ledger.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

class InternalPostingControllerIntegrationTest extends RestControllerAbstractTest {

  private static final Instant POSTED_AT = Instant.parse("2026-12-01T10:15:30.123456Z");

  private final PostingRepository postings;
  private final TransactionTemplate transaction;

  @Autowired
  InternalPostingControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, PostingRepository postings,
    TransactionTemplate transaction) {
    super(objectMapper, mockMvc);
    this.postings = postings;
    this.transaction = transaction;
  }

  @Test
  void shouldAnswerThePostingsOfAnExchange() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var posting = Posting.createNew(postingRequestBuilder().exchangeId(exchangeId).reference("deposit:" + exchangeId)
      .build(), POSTED_AT);
    transaction.executeWithoutResult(status -> postings.save(posting));
    var expected = new PostingPageResponse(List.of(new PostingResponse(posting.publicId(), exchangeId,
      "deposit:" + exchangeId, "Deposit received", POSTED_AT, List.of(
        new PostingEntry(Account.CUSTODY, Side.DEBIT, Asset.BTC, new BigDecimal("0.50000000")),
        new PostingEntry(Account.OWED_TO_GUESTS, Side.CREDIT, Asset.BTC, new BigDecimal("0.50000000"))))),
      0, 20, 1);

    // when
    var result = mockMvc.perform(get("/internal/v1/exchanges/{exchangeId}/postings", exchangeId)).andReturn();

    // then
    assertThat(responseReader.read(result, PostingPageResponse.class)).isEqualTo(expected);
  }

  @Test
  void shouldAnswerAnEmptyPageForAnExchangeWithNoPostings() throws Exception {
    // when
    var result = mockMvc.perform(get("/internal/v1/exchanges/{exchangeId}/postings", UUID.randomUUID())
      .param("page", "2").param("size", "100")).andReturn();

    // then
    assertThat(responseReader.read(result, PostingPageResponse.class))
      .isEqualTo(new PostingPageResponse(List.of(), 2, 100, 0));
  }

  @ParameterizedTest
  @CsvSource({
    "size, 101, must be less than or equal to 100",
    "size, 0, must be greater than or equal to 1",
    "page, -1, must be greater than or equal to 0"})
  void shouldRefuseAPageOutsideTheLimits(String parameter, String value, String message) throws Exception {
    // when
    var result = mockMvc.perform(get("/internal/v1/exchanges/{exchangeId}/postings", UUID.randomUUID())
      .param(parameter, value)).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
      Map.of(parameter, List.of(message)));
  }

  @Test
  void shouldRefuseAnExchangeIdThatIsNotAUuid() throws Exception {
    // when
    var result = mockMvc.perform(get("/internal/v1/exchanges/not-a-uuid/postings")).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
      Map.of("exchangeId", List.of("has an unsupported value")));
  }
}
