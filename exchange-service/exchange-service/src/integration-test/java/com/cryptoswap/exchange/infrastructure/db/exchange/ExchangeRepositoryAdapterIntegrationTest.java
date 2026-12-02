package com.cryptoswap.exchange.infrastructure.db.exchange;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweptExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exceptions.ExchangeAlreadyExistsException;
import com.cryptoswap.exchange.domain.exchange.CreationRequestRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.Channel;
import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class ExchangeRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final UUID OTHER_EXCHANGE_ID = UUID.fromString("0f1e2d3c-4b5a-4968-8776-655443322110");
  private static final IdempotencyKey OTHER_KEY = IdempotencyKey.parse("1c2d3e4f-5a6b-4c7d-8e9f-0a1b2c3d4e5f");

  private final ExchangeRepository exchanges;
  private final CreationRequestRepository creationRequests;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  ExchangeRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, ExchangeRepository exchanges,
    CreationRequestRepository creationRequests, JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.exchanges = exchanges;
    this.creationRequests = creationRequests;
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void clearExchanges() {
    jdbcTemplate.update("delete from exchange");
    jdbcTemplate.update("delete from exchange_creation_request");
  }

  @Nested
  class ExchangeTests {

    @Test
    void shouldReadBackTheExchangeItSaved() {
      // given
      var exchange = createdExchange();
      exchanges.save(exchange);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(exchange);
    }

    @Test
    void shouldReadBackADepositSavedOnARecordedExchange() {
      // given
      exchanges.save(createdExchange());
      var recorded = exchanges.findByPublicId(SOME_EXCHANGE_ID).orElseThrow();
      var confirming = depositSeen(recorded, seenDeposit(1), REQUIRED_CONFIRMATIONS).getLast()
        .exchange();
      exchanges.save(confirming);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(confirming);
    }

    @Test
    void shouldReadBackASweepWithItsHashAndFee() {
      // given
      var swept = sweptExchange();
      exchanges.save(swept);

      // when
      var actual = exchanges.findByPublicId(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).get().usingRecursiveComparison().ignoringFields("version")
        .isEqualTo(swept);
    }

    @Test
    void shouldStoreTheSweepFeeAsJsonText() {
      // given
      exchanges.save(sweptExchange());

      // when
      var stored = jdbcTemplate.queryForObject(
        "select json_unquote(json_extract(sweep, '$.networkFee')) from exchange where public_id = ?", String.class,
        SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isEqualTo("0.0001");
    }

    @Test
    void shouldStoreTheDepositAsJsonWithItsAmountAsText() {
      // given
      exchanges.save(confirmingExchange());

      // when
      var stored = jdbcTemplate.queryForObject(
        "select json_unquote(json_extract(deposit, '$.amount')) from exchange where public_id = ?", String.class,
        SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isEqualTo("0.5");
    }

    @Test
    void shouldFindNoExchangeForAnUnknownId() {
      // when
      var actual = exchanges.findByPublicId(OTHER_EXCHANGE_ID);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldRefuseASecondExchangeWithTheSameExchangeId() {
      // given
      exchanges.save(createdExchange());
      var sameId = createdExchange(SOME_EXCHANGE_ID, OTHER_KEY);

      // when / then
      assertThatThrownBy(() -> exchanges.save(sameId))
        .isInstanceOf(ExchangeAlreadyExistsException.class)
        .hasMessage("Exchange %s is already recorded".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefuseASecondExchangeWithTheSameKey() {
      // given
      exchanges.save(createdExchange());
      var sameKey = createdExchange(OTHER_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY);

      // when / then
      assertThatThrownBy(() -> exchanges.save(sameKey))
        .isInstanceOf(ExchangeAlreadyExistsException.class)
        .hasMessage("Exchange %s is already recorded".formatted(OTHER_EXCHANGE_ID));
    }

    @Test
    void shouldKeepOnlyTheHashOfTheActionSecret() {
      // given
      var exchange = createdExchange();
      exchanges.save(exchange);

      // when
      var stored = jdbcTemplate.queryForObject("select action_secret_hash from exchange where public_id = ?",
        String.class, SOME_EXCHANGE_ID.toString());

      // then
      assertThat(stored).isEqualTo(exchange.actionSecretHash().value());
    }
  }

  @Nested
  class CreationRequestTests {

    @Test
    void shouldBindANewKey() {
      // when
      var actual = creationRequests.bind(SOME_CREATION_REQUEST);

      // then
      assertThat(actual).isEqualTo(SOME_CREATION_REQUEST);
    }

    @Test
    void shouldAnswerTheBindingOnRecordForAKeyAlreadyBound() {
      // given
      creationRequests.bind(SOME_CREATION_REQUEST);
      var later = new CreationRequest(Channel.WEB, SOME_IDEMPOTENCY_KEY, "the hash of another request",
        OTHER_EXCHANGE_ID);

      // when
      var actual = creationRequests.bind(later);

      // then
      assertThat(actual).isEqualTo(SOME_CREATION_REQUEST);
    }

    @Test
    void shouldBindAnotherKeyApart() {
      // given
      creationRequests.bind(SOME_CREATION_REQUEST);
      var other = new CreationRequest(Channel.WEB, OTHER_KEY, SOME_CREATION_REQUEST.payloadHash(),
        OTHER_EXCHANGE_ID);

      // when
      var actual = creationRequests.bind(other);

      // then
      assertThat(actual).isEqualTo(other);
    }
  }
}
