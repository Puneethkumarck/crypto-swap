package com.cryptoswap.venue.infrastructure.db.depositwatch;

import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.REQUEST_CLOCK;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.aWatchDeposit;
import static com.cryptoswap.venue.test.fixtures.DepositWatchFixtures.openWatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.depositwatch.DepositWatchRepository;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.exceptions.DepositWatchRaceException;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class DepositWatchRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final DepositWatchRepository repository;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  DepositWatchRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, DepositWatchRepository repository,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.repository = repository;
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void clearWatches() {
    jdbcTemplate.update("delete from deposit_watch");
  }

  @Test
  void shouldSaveAndFindAWatchByIdAndReference() {
    // given
    var watch = openWatch();

    // when
    var saved = repository.save(watch);

    // then
    assertThat(repository.findById(watch.id())).contains(saved);
    assertThat(repository.findByReference(watch.idempotencyReference())).contains(saved);
    assertThat(saved).usingRecursiveComparison().ignoringFields("version").isEqualTo(watch);
  }

  @Test
  void shouldKeepTheCreditedAmountInTheWatchsAsset() {
    // given
    var saved = repository.save(openWatch(aWatchDeposit().asset(Asset.ETH).build()));
    var credited = saved.credit(new CryptoAmount(new BigDecimal("0.123456789012345678"), Asset.ETH), REQUEST_CLOCK);

    // when
    var actual = repository.save(credited);

    // then
    assertThat(repository.findById(saved.id()).map(DepositWatch::creditedAmount))
      .contains(new CryptoAmount(new BigDecimal("0.123456789012345678"), Asset.ETH));
    assertThat(actual.creditedAt()).isEqualTo(REQUEST_CLOCK.instant());
  }

  @Test
  void shouldRefuseASecondWatchWithTheSameReferenceAsARace() {
    // given
    repository.save(openWatch());
    var second = openWatch(aWatchDeposit().exchangeId(UUID.randomUUID()).build());

    // when / then
    assertThatThrownBy(() -> repository.save(second)).isInstanceOf(DepositWatchRaceException.class);
  }

  @Test
  void shouldListOpenWatchesOldestFirstUpToTheLimit() {
    // given
    var oldest = repository.save(DepositWatch.open(aWatchDeposit().idempotencyReference("a").build(),
      Clock.fixed(REQUEST_CLOCK.instant().minus(Duration.ofHours(2)), ZoneOffset.UTC)));
    var middle = repository.save(DepositWatch.open(aWatchDeposit().idempotencyReference("b").build(),
      Clock.fixed(REQUEST_CLOCK.instant().minus(Duration.ofHours(1)), ZoneOffset.UTC)));
    repository.save(DepositWatch.open(aWatchDeposit().idempotencyReference("c").build(), REQUEST_CLOCK));
    var credited = repository.save(openWatch(aWatchDeposit().idempotencyReference("d").build()));
    repository.save(credited.credit(new CryptoAmount(BigDecimal.ONE, Asset.USDT), REQUEST_CLOCK));

    // when
    var actual = repository.findWatching(2);

    // then
    assertThat(actual).containsExactly(oldest.id(), middle.id());
  }
}
