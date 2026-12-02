package com.cryptoswap.exchange.infrastructure.db.creationpause;

import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.ETH_BTC_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.RESUME_REASON;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.pausedCreation;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.creationpause.CreationPauseRepository;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class CreationPauseRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final CreationPauseRepository pauses;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  CreationPauseRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, CreationPauseRepository pauses,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.pauses = pauses;
    this.jdbcTemplate = jdbcTemplate;
  }

  // Before and after, so no pause is left for another class that shares the context.
  @BeforeEach
  @AfterEach
  void clearPauses() {
    jdbcTemplate.update("delete from exchange_creation_pause");
  }

  @Test
  void shouldReadBackThePauseItSaved() {
    // given
    var pause = pausedCreation(BTC_ETH_SCOPE);
    pauses.save(pause);

    // when
    var actual = pauses.findByScope(BTC_ETH_SCOPE);

    // then
    assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(pause);
  }

  @Test
  void shouldKeepEveryChangeOfAScope() {
    // given
    var saved = pauses.save(pausedCreation(BTC_ETH_SCOPE));
    var resumed = pauses.save(saved.resume(BOB_USER, RESUME_REASON, SOME_ACTION_CLOCK).creationPause());

    // when
    var actual = pauses.findByScope(BTC_ETH_SCOPE);

    // then
    assertThat(actual).get().usingRecursiveComparison().isEqualTo(resumed);
  }

  @Test
  void shouldFindNoPauseForAScopeNeverPaused() {
    // when
    var actual = pauses.findByScope(ETH_BTC_SCOPE);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldFindThePausesOfTheGivenScopesOnly() {
    // given
    var all = pauses.save(pausedCreation(CreationScope.ALL));
    var btcEth = pauses.save(pausedCreation(BTC_ETH_SCOPE));
    pauses.save(pausedCreation(ETH_BTC_SCOPE));

    // when
    var actual = pauses.findByScopes(List.of(CreationScope.ALL, BTC_ETH_SCOPE));

    // then
    assertThat(actual).usingRecursiveComparison().ignoringCollectionOrder().isEqualTo(List.of(all, btcEth));
  }

  @Test
  void shouldFindOnlyWhatIsPaused() {
    // given
    var all = pauses.save(pausedCreation(CreationScope.ALL));
    var btcEth = pauses.save(pausedCreation(BTC_ETH_SCOPE));
    pauses.save(btcEth.resume(BOB_USER, RESUME_REASON, SOME_ACTION_CLOCK).creationPause());

    // when
    var actual = pauses.findPaused();

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(all));
  }

  @Test
  void shouldRefuseASecondFirstPauseOfTheSameScope() {
    // given
    pauses.save(pausedCreation(BTC_ETH_SCOPE));
    var second = pausedCreation(BTC_ETH_SCOPE);

    // when / then
    assertThatThrownBy(() -> pauses.save(second))
      .isExactlyInstanceOf(ConcurrentChangeException.class)
      .hasMessage("The creation pause of BTC-ETH was changed at the same moment; send the change again");
  }

  @Test
  void shouldRefuseAChangeMadeOnAStaleCopy() {
    // given
    var saved = pauses.save(pausedCreation(BTC_ETH_SCOPE));
    pauses.save(saved.resume(BOB_USER, RESUME_REASON, SOME_ACTION_CLOCK).creationPause());
    var stale = saved.resume(BOB_USER, "Also back", SOME_ACTION_CLOCK).creationPause();

    // when / then
    assertThatThrownBy(() -> pauses.save(stale))
      .isExactlyInstanceOf(ConcurrentChangeException.class)
      .hasMessage("The creation pause of BTC-ETH was changed at the same moment; send the change again");
  }

  @Test
  void shouldStoreTheCurrentStatusBesideTheHistory() {
    // given
    var saved = pauses.save(pausedCreation(BTC_ETH_SCOPE));
    pauses.save(saved.resume(BOB_USER, RESUME_REASON, SOME_ACTION_CLOCK).creationPause());

    // when
    var actual = jdbcTemplate.queryForObject("select status from exchange_creation_pause where scope = 'BTC-ETH'",
      String.class);

    // then
    assertThat(actual).isEqualTo(CreationPause.Status.RESUMED.name());
  }

  @Test
  void shouldKeepTheReasonOfEveryChange() {
    // given
    var saved = pauses.save(pausedCreation(BTC_ETH_SCOPE));
    pauses.save(saved.resume(BOB_USER, RESUME_REASON, SOME_ACTION_CLOCK).creationPause());

    // when
    var actual = jdbcTemplate.queryForList(
      "select reason from exchange_creation_pause_history order by position", String.class);

    // then
    assertThat(actual).containsExactly(SOME_REASON, RESUME_REASON);
  }
}
