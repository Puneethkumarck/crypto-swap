package com.cryptoswap.custody.application.config;

import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

// The pool gauges read from MySQL at each scrape (#46). The test profiles give ETH capacity 3 and low level 2, and BTC
// capacity 2 and low level 0.
class DepositAddressPoolGaugesIntegrationTest extends FullContextIntegrationTest {

  private final MeterRegistry registry;
  private final DepositAddressRepository repository;
  private final JdbcTemplate jdbcTemplate;

  private record Reading(double remaining, double low) {
  }

  @Autowired
  DepositAddressPoolGaugesIntegrationTest(ObjectMapper objectMapper, MeterRegistry registry,
    DepositAddressRepository repository, JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.registry = registry;
    this.repository = repository;
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void emptyThePools() {
    jdbcTemplate.update("DELETE FROM deposit_address");
  }

  @Test
  void shouldReadLowBelowTheLevel() {
    // given
    hold(Asset.ETH);
    hold(Asset.ETH);

    // when
    var actual = readingOf(Asset.ETH);

    // then
    assertThat(actual).isEqualTo(new Reading(1, 1));
  }

  @Test
  void shouldNotReadLowAtTheLevel() {
    // given
    hold(Asset.ETH);

    // when
    var actual = readingOf(Asset.ETH);

    // then
    assertThat(actual).isEqualTo(new Reading(2, 0));
  }

  @Test
  void shouldNotReadLowOnceAnAddressIsReleased() {
    // given
    hold(Asset.ETH);
    var released = hold(Asset.ETH);
    var whileLow = readingOf(Asset.ETH);
    jdbcTemplate.update("DELETE FROM deposit_address WHERE exchange_id = ?", released.toString());

    // when
    var actual = readingOf(Asset.ETH);

    // then
    assertThat(whileLow).isEqualTo(new Reading(1, 1));
    assertThat(actual).isEqualTo(new Reading(2, 0));
  }

  @Test
  void shouldNeverReadLowForALevelOfZero() {
    // given
    hold(Asset.BTC);
    hold(Asset.BTC);

    // when
    var actual = readingOf(Asset.BTC);

    // then
    assertThat(actual).isEqualTo(new Reading(0, 0));
  }

  private UUID hold(Asset asset) {
    var exchangeId = UUID.randomUUID();
    var bytes = new byte[20];
    ThreadLocalRandom.current().nextBytes(bytes);
    repository.save(heldAddress(asset, "0x" + HexFormat.of().formatHex(bytes), exchangeId));
    return exchangeId;
  }

  private Reading readingOf(Asset asset) {
    return new Reading(
      registry.get(DepositAddressPoolGauges.REMAINING).tag("asset", asset.name()).gauge().value(),
      registry.get(DepositAddressPoolGauges.LOW).tag("asset", asset.name()).gauge().value());
  }
}
