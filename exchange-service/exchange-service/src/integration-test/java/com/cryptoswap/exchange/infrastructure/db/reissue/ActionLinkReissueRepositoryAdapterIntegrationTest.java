package com.cryptoswap.exchange.infrastructure.db.reissue;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueIpKey;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueExchangeCreatedFrom;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_ACTION_LINK_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_KEY;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_MESSAGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.notice.ActionLinkReissueRepository;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// One reissue per Exchange and key, its outcome written once (#43).
class ActionLinkReissueRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  // A time with odd microseconds, as a real clock gives (learnings, #32).
  private static final Clock SOME_CLOCK = Clock.fixed(Instant.parse("2026-12-05T10:15:30.946765Z"), ZoneOffset.UTC);

  private final ActionLinkReissueRepository reissues;
  private final ExchangeRepository exchanges;

  @Autowired
  ActionLinkReissueRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, ActionLinkReissueRepository reissues,
    ExchangeRepository exchanges) {
    super(objectMapper);
    this.reissues = reissues;
    this.exchanges = exchanges;
  }

  @Test
  void shouldReadBackAnOrder() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var ordered = reissues.order(ActionLinkReissue.order(exchange.id(), SOME_ACTION_LINK_ORDER, SOME_CLOCK));

    // when
    var actual = reissues.find(exchange.id(), SOME_REISSUE_KEY);

    // then
    assertThat(actual).contains(ordered);
  }

  @Test
  void shouldReadBackItsOutcome() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var ordered = reissues.order(ActionLinkReissue.order(exchange.id(), SOME_ACTION_LINK_ORDER, SOME_CLOCK));
    var sent = reissues.settle(ordered.settle(new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID), SOME_CLOCK));

    // when
    var actual = reissues.find(exchange.id(), SOME_REISSUE_KEY);

    // then
    assertThat(actual).contains(sent);
  }

  @Test
  void shouldFindNoOrderWithAnotherKey() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    reissues.order(ActionLinkReissue.order(exchange.id(), SOME_ACTION_LINK_ORDER, SOME_CLOCK));

    // when
    var actual = reissues.find(exchange.id(), "ops-link-2");

    // then
    assertThat(actual).isEqualTo(Optional.empty());
  }

  @Test
  void shouldRefuseASecondOrderWithTheSameKey() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var order = ActionLinkReissue.order(exchange.id(), SOME_ACTION_LINK_ORDER, SOME_CLOCK);
    reissues.order(order);

    // when / then
    assertThatThrownBy(() -> reissues.order(order))
      .isInstanceOf(ConcurrentChangeException.class)
      .hasMessage("A link was reissued with the Idempotency-Key ops-link-1 at the same moment; send the change again");
  }

  // Keys compare as sent: another case is another key.
  @Test
  void shouldFindNoOrderWithTheKeyInAnotherCase() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    reissues.order(ActionLinkReissue.order(exchange.id(), SOME_ACTION_LINK_ORDER, SOME_CLOCK));

    // when
    var actual = reissues.find(exchange.id(), SOME_REISSUE_KEY.toUpperCase(Locale.ROOT));

    // then
    assertThat(actual).isEqualTo(Optional.empty());
  }

  // Two retries that both sent settle it once: the second answers the first's outcome.
  @Test
  void shouldKeepTheFirstOutcome() {
    // given
    var exchange = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
    var ordered = reissues.order(ActionLinkReissue.order(exchange.id(), SOME_ACTION_LINK_ORDER, SOME_CLOCK));
    var sent = reissues.settle(ordered.settle(new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID), SOME_CLOCK));

    // when
    var actual = reissues.settle(ordered.settle(new EmailReceipt.Undeliverable(), SOME_CLOCK));

    // then
    assertThat(actual).isEqualTo(sent);
  }
}
