package com.cryptoswap.venue.infrastructure.db.venueorder;

import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.CLAIM;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.SETTLE_CLOCK;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.VENUE_ORDER_REFERENCE;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.aPlaceVenueOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.newOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.VenueOrderRaceException;
import com.cryptoswap.venue.domain.venueorder.VenueOrderRepository;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueFill;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

class VenueOrderRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final VenueOrderRepository repository;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  VenueOrderRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, VenueOrderRepository repository,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.repository = repository;
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void clearOrders() {
    jdbcTemplate.update("delete from venue_order");
  }

  @Test
  void shouldSaveAndFindAnOrderByPublicIdAndReference() {
    // given
    var order = newOrder();

    // when
    var saved = repository.save(order);

    // then
    assertThat(repository.findByPublicId(order.publicId())).contains(saved);
    assertThat(repository.findByReference(order.idempotencyReference())).contains(saved);
    assertThat(saved).usingRecursiveComparison().ignoringFields("version").isEqualTo(order);
  }

  @Test
  void shouldKeepTheFillInItsAssetsAcrossTheWideColumns() {
    // given
    var saved = repository.save(newOrder(aPlaceVenueOrder()
      .amount(new CryptoAmount(new BigDecimal("1.123456789012345678"), Asset.ETH)).build()));
    var completed = saved.complete(new VenueFill(VENUE_ORDER_REFERENCE, new BigDecimal("1.1234"),
      new BigDecimal("3370.2"), new BigDecimal("3.3702"), new BigDecimal("0.00005")), SETTLE_CLOCK).venueOrder();

    // when
    var actual = repository.save(completed);

    // then
    assertThat(repository.findByPublicId(saved.publicId())).contains(actual);
    assertThat(actual).usingRecursiveComparison().ignoringFields("version").isEqualTo(completed);
  }

  @Test
  void shouldRefuseASecondOrderWithTheSameReferenceAsARace() {
    // given
    repository.save(newOrder());
    var second = newOrder(aPlaceVenueOrder().exchangeId(UUID.randomUUID()).build());

    // when / then
    assertThatThrownBy(() -> repository.save(second))
      .isInstanceOf(VenueOrderRaceException.class)
      .hasMessage("A Venue Order with reference %s was recorded concurrently".formatted(second.idempotencyReference()));
  }

  @Test
  void shouldRefuseASaveOfAnOrderThatChangedSinceItWasRead() {
    // given
    var saved = repository.save(newOrder());
    repository.save(saved.claim(CLAIM_ENDED_CLOCK, CLAIM).venueOrder());
    var stale = saved.recordPlacementAttempt(CLAIM_ENDED_CLOCK, CLAIM).venueOrder();

    // when / then
    assertThatThrownBy(() -> repository.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);
  }
}
