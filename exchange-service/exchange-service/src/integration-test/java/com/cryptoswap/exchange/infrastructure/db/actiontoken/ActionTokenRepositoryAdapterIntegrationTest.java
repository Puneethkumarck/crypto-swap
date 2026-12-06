package com.cryptoswap.exchange.infrastructure.db.actiontoken;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueIpKey;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueExchangeCreatedFrom;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.exchange.ActionTokenGenerator;
import com.cryptoswap.exchange.domain.exchange.ActionTokenRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenPurpose;
import com.cryptoswap.exchange.domain.exchange.model.core.IssuedActionToken;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

// Only an action token's hash is stored, with its Exchange, purpose and time (ADR-0009, #41).
class ActionTokenRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final Instant SOME_TIME = Instant.parse("2026-12-05T10:15:30.123457Z");

  private final ActionTokenRepository tokens;
  private final ActionTokenGenerator generator;
  private final ExchangeRepository exchanges;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  ActionTokenRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, ActionTokenRepository tokens,
    ActionTokenGenerator generator, ExchangeRepository exchanges, JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.tokens = tokens;
    this.generator = generator;
    this.exchanges = exchanges;
    this.jdbcTemplate = jdbcTemplate;
  }

  @Test
  void shouldReadBackTheHashesOfTheExchangesOwnTokensOnly() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var other = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var token = generator.next();
    tokens.save(new IssuedActionToken(exchange.id(), token.hash(), ActionTokenPurpose.APPROVAL_NEEDED_NOTICE,
      SOME_TIME));
    tokens.save(new IssuedActionToken(other.id(), generator.next().hash(),
      ActionTokenPurpose.REFUND_ADDRESS_NEEDED_NOTICE, SOME_TIME));

    // when
    var actual = tokens.hashesIssuedAfter(exchange.id(), Instant.EPOCH);

    // then
    assertThat(actual).containsExactly(token.hash());
  }

  // A token issued exactly at the instant is not after it, so it has expired.
  @Test
  void shouldReadOnlyTheHashesOfTokensIssuedAfterTheInstant() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var expired = generator.next();
    var atTheInstant = generator.next();
    var fresh = generator.next();
    tokens.save(new IssuedActionToken(exchange.id(), expired.hash(), ActionTokenPurpose.APPROVAL_NEEDED_NOTICE,
      SOME_TIME.minusSeconds(1)));
    tokens.save(new IssuedActionToken(exchange.id(), atTheInstant.hash(), ActionTokenPurpose.APPROVAL_NEEDED_NOTICE,
      SOME_TIME));
    tokens.save(new IssuedActionToken(exchange.id(), fresh.hash(), ActionTokenPurpose.REFUND_ADDRESS_NEEDED_NOTICE,
      SOME_TIME.plusNanos(1000)));

    // when
    var actual = tokens.hashesIssuedAfter(exchange.id(), SOME_TIME);

    // then
    assertThat(actual).containsExactly(fresh.hash());
  }

  @Test
  void shouldReadNoHashesForAnExchangeWithNoTokens() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));

    // when
    var actual = tokens.hashesIssuedAfter(exchange.id(), Instant.EPOCH);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldStoreTheHashPurposeAndTimeButNeverTheToken() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var token = generator.next();

    // when
    tokens.save(new IssuedActionToken(exchange.id(), token.hash(), ActionTokenPurpose.APPROVAL_NEEDED_NOTICE,
      SOME_TIME));

    // then
    var row = jdbcTemplate.queryForMap(
      "select exchange_id, token_hash, purpose from exchange_action_token where exchange_id = ?",
      exchange.id().toString());
    assertThat(row).isEqualTo(Map.of("exchange_id", exchange.id().toString(), "token_hash", token.hash().value(),
      "purpose", "APPROVAL_NEEDED_NOTICE"));
    var columns = jdbcTemplate.queryForList("select column_name from information_schema.columns "
      + "where table_schema = database() and table_name = 'exchange_action_token'", String.class);
    assertThat(columns).containsExactlyInAnyOrder("id", "exchange_id", "token_hash", "purpose", "issued_at");
  }
}
