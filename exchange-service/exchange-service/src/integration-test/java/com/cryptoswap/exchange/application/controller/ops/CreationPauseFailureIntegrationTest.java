package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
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
import org.springframework.test.web.servlet.MockMvc;

// The pause route when its operator action cannot be recorded: the pause is not kept either
// (operator-audit-trail spec, change and record together). The database itself refuses the action, through
// a check constraint this class adds for its test and drops afterwards; nothing is mocked.
class CreationPauseFailureIntegrationTest extends RestControllerAbstractTest {

  // The one reason the audit trail refuses while the constraint is in place.
  private static final String REFUSED_REASON = "The audit trail refuses this reason";

  private final JdbcTemplate jdbcTemplate;

  @Autowired
  CreationPauseFailureIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void refuseOneReason() {
    clearPausesAndActions();
    jdbcTemplate.execute("alter table exchange_operator_action add constraint chk_test_refused_reason check "
      + "(reason <> '" + REFUSED_REASON + "')");
  }

  // So no pause and no constraint are left for another class that shares the context.
  @AfterEach
  void acceptEveryReason() {
    jdbcTemplate.execute("alter table exchange_operator_action drop check chk_test_refused_reason");
    clearPausesAndActions();
  }

  @Test
  void shouldKeepNoPauseWhenItsOperatorActionCannotBeRecorded() throws Exception {
    // given
    var request = PAUSE_BTC_ETH.toBuilder().reason(REFUSED_REASON).build();

    // when
    var result = mockMvc.perform(post(OpsRoutes.PAUSE_CREATION).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(request))).andReturn();

    // then
    assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
      HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
    assertThat(count("exchange_creation_pause")).isZero();
    assertThat(count("exchange_creation_pause_history")).isZero();
    assertThat(count("exchange_operator_action")).isZero();
  }

  private void clearPausesAndActions() {
    jdbcTemplate.update("delete from exchange_creation_pause");
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  private @Nullable Integer count(String table) {
    return jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
  }
}
