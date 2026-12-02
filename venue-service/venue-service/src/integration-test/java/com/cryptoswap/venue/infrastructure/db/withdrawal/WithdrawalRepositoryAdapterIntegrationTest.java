package com.cryptoswap.venue.infrastructure.db.withdrawal;

import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.CLAIM;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.REQUEST_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SETTLE_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.TRANSACTION_HASH;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.VENUE_WITHDRAWAL_REFERENCE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.aRequestWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.newWithdrawal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.WithdrawalRaceException;
import com.cryptoswap.venue.domain.withdrawal.WithdrawalRepository;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import com.cryptoswap.venue.domain.withdrawal.model.events.RequestWithdrawal;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

class WithdrawalRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final WithdrawalRepository repository;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  WithdrawalRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, WithdrawalRepository repository,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.repository = repository;
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void clearWithdrawals() {
    jdbcTemplate.update("delete from venue_withdrawal");
  }

  private static RequestWithdrawal forANewExchange() {
    var exchangeId = UUID.randomUUID();
    return aRequestWithdrawal().exchangeId(exchangeId).idempotencyReference("withdrawal-" + exchangeId).build();
  }

  private Withdrawal savedAndAccepted() {
    var saved = repository.save(newWithdrawal(forANewExchange()));
    var attempted = repository.save(saved.recordSendAttempt(REQUEST_CLOCK, CLAIM).withdrawal());
    return repository.save(attempted.accept(VENUE_WITHDRAWAL_REFERENCE, REQUEST_CLOCK).withdrawal());
  }

  @Test
  void shouldSaveAndFindAWithdrawalByIdPublicIdAndReference() {
    // given
    var withdrawal = newWithdrawal();

    // when
    var saved = repository.save(withdrawal);

    // then
    assertThat(repository.findById(withdrawal.id())).contains(saved);
    assertThat(repository.findByPublicId(withdrawal.publicId())).contains(saved);
    assertThat(repository.findByReference(withdrawal.idempotencyReference())).contains(saved);
    assertThat(saved).usingRecursiveComparison().ignoringFields("version").isEqualTo(withdrawal);
  }

  @Test
  void shouldKeepTheAmountAndFeeInTheirAssetAcrossTheWideColumns() {
    // given
    var saved = repository.save(newWithdrawal(aRequestWithdrawal()
      .amount(new CryptoAmount(new BigDecimal("1.123456789012345678"), Asset.ETH)).build()));
    var attempted = repository.save(saved.recordSendAttempt(REQUEST_CLOCK, CLAIM).withdrawal());
    var accepted = repository.save(attempted.accept(VENUE_WITHDRAWAL_REFERENCE, REQUEST_CLOCK).withdrawal());
    var completed = accepted.complete(TRANSACTION_HASH, new BigDecimal("0.000420000000000001"), SETTLE_CLOCK)
      .withdrawal();

    // when
    var actual = repository.save(completed);

    // then
    assertThat(repository.findByPublicId(saved.publicId())).contains(actual);
    assertThat(actual).usingRecursiveComparison().ignoringFields("version").isEqualTo(completed);
  }

  @Test
  void shouldRefuseASecondWithdrawalWithTheSameReferenceAsARace() {
    // given
    repository.save(newWithdrawal());
    var second = newWithdrawal(aRequestWithdrawal().exchangeId(UUID.randomUUID()).build());

    // when / then
    assertThatThrownBy(() -> repository.save(second))
      .isInstanceOf(WithdrawalRaceException.class)
      .hasMessage("A withdrawal with reference %s was recorded concurrently".formatted(second.idempotencyReference()));
  }

  @Test
  void shouldRefuseASaveOfAWithdrawalThatChangedSinceItWasRead() {
    // given
    var saved = repository.save(newWithdrawal());
    repository.save(saved.claim(CLAIM_ENDED_CLOCK, CLAIM).withdrawal());
    var stale = saved.recordSendAttempt(CLAIM_ENDED_CLOCK, CLAIM).withdrawal();

    // when / then
    assertThatThrownBy(() -> repository.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);
  }

  @Test
  void shouldPageThroughTheWithdrawalsAwaitingConfirmationInTheOrderTheyWereRequested() {
    // given
    repository.save(newWithdrawal(forANewExchange()));
    var first = savedAndAccepted();
    var second = savedAndAccepted();
    var third = savedAndAccepted();

    // when
    var page = repository.findAwaitingConfirmationAfter(first.id(), 1);

    // then
    assertThat(page).containsExactly(second.id());
    assertThat(repository.findAwaitingConfirmationAfter(null, 10)).containsExactly(first.id(), second.id(),
      third.id());
  }
}
