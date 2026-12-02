package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.creationpause.CreationPauseRepository;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// The pause route when a write fails: a pause whose operator action cannot be recorded is not kept, and a
// change another operator's change beat is refused with 409 and records nothing (creation-pause and
// operator-audit-trail specs). The repositories are spied on only to make one write fail; everything
// else runs for real.
class CreationPauseFailureIntegrationTest extends RestControllerAbstractTest {

  private final JdbcTemplate jdbcTemplate;

  @MockitoSpyBean
  private CreationPauseRepository pauses;

  @MockitoSpyBean
  private OperatorActionRepository actions;

  @Autowired
  CreationPauseFailureIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
  }

  // Before and after, so no pause is left for another class that shares the context.
  @BeforeEach
  @AfterEach
  void clearPausesAndActions() {
    jdbcTemplate.update("delete from exchange_creation_pause");
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  @Test
  void shouldKeepNoPauseWhenItsOperatorActionCannotBeRecorded() throws Exception {
    // given
    willThrow(new IllegalStateException("The audit trail is unavailable")).given(actions).save(any());

    // when
    var result = pause();

    // then
    assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
      HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
    assertThat(count("exchange_creation_pause")).isZero();
    assertThat(count("exchange_creation_pause_history")).isZero();
  }

  @Test
  void shouldRefuseAChangeAnotherChangeBeatAndRecordNothing() throws Exception {
    // given
    willThrow(ConcurrentChangeException.ofCreationPause("BTC-ETH", new IllegalStateException("Duplicate scope")))
      .given(pauses).save(any());

    // when
    var result = pause();

    // then
    assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.CONCURRENT_CHANGE,
      "The creation pause of BTC-ETH was changed at the same moment; send the change again");
    assertThat(count("exchange_operator_action")).isZero();
  }

  private MvcResult pause() throws Exception {
    return mockMvc.perform(post(OpsRoutes.PAUSE_CREATION).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(PAUSE_BTC_ETH))).andReturn();
  }

  private @Nullable Integer count(String table) {
    return jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
  }
}
