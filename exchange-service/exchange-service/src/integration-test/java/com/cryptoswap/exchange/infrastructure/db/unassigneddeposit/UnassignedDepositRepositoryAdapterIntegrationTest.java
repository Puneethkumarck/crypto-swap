package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FEE_PAID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.bothPostingsRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.confirmingDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.dropPostingRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.feePostingRetried;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.unassignedSeenDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.unassigneddeposit.UnassignedDepositRepository;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositSummary;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.query.ListUnassignedDepositsQuery;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

class UnassignedDepositRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final UnassignedDepositRepository deposits;
  private final JdbcTemplate jdbcTemplate;
  private final TransactionTemplate transaction;

  @Autowired
  UnassignedDepositRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, UnassignedDepositRepository deposits,
    JdbcTemplate jdbcTemplate, TransactionTemplate transaction) {
    super(objectMapper);
    this.deposits = deposits;
    this.jdbcTemplate = jdbcTemplate;
    this.transaction = transaction;
  }

  @BeforeEach
  @AfterEach
  void clearDeposits() {
    jdbcTemplate.update("delete from exchange_unassigned_deposit");
  }

  @Test
  void shouldReadBackADepositWithItsReturnByEveryKey() {
    // given
    var deposit = returnTriggered();
    deposits.save(deposit);

    // when
    var byPublicId = deposits.findByPublicId(deposit.publicId());
    var byKey = deposits.findByKey(deposit.key());
    var locked = transaction.execute(status -> deposits.getAndLock(deposit.publicId()));

    // then
    assertThat(byPublicId).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(deposit);
    assertThat(byKey).isEqualTo(byPublicId);
    assertThat(locked).isEqualTo(byPublicId);
  }

  @Test
  void shouldReadBackTheRetriesOfBothPostingsInOrder() {
    // given
    var deposit = bothPostingsRetried();
    deposits.save(deposit);

    // when
    var actual = deposits.findByPublicId(deposit.publicId());

    // then
    assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(deposit);
    assertThat(actual).get().extracting(UnassignedDeposit::returnPostingReference)
      .isEqualTo(deposit.key() + ":RETURN_POSTING_TRIGGERED:1:2");
  }

  @Test
  void shouldReadBackAFeeRetry() {
    // given
    var deposit = feePostingRetried();
    deposits.save(deposit);

    // when
    var actual = deposits.findByPublicId(deposit.publicId());

    // then
    assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(deposit);
    assertThat(actual).get().extracting(UnassignedDeposit::returnFeePostingReference)
      .isEqualTo(deposit.key() + ":RETURN_FEE_POSTING_TRIGGERED:1:2");
  }

  @Test
  void shouldReadBackADropRetry() {
    // given
    var deposit = dropPostingRetried();
    deposits.save(deposit);

    // when
    var actual = deposits.findByPublicId(deposit.publicId());

    // then
    assertThat(actual).get().usingRecursiveComparison().ignoringFields("version").isEqualTo(deposit);
    assertThat(actual).get().extracting(UnassignedDeposit::dropPostingReference)
      .isEqualTo(deposit.key() + ":DEPOSIT_DROPPED:2");
  }

  @Test
  void shouldKeepEveryChangeAndTheReturnsFee() {
    // given
    var saved = deposits.save(returnTriggered());
    var completed = deposits.save(saved.returnCompleted(RETURN_HASH, FEE_PAID, SOME_DEPOSIT_CLOCK)
      .unassignedDeposit());

    // when
    var actual = deposits.findByPublicId(completed.publicId());

    // then
    assertThat(actual).contains(completed);
    assertThat(jdbcTemplate.queryForObject("select deposit_return ->> '$.networkFee' from exchange_unassigned_deposit",
      String.class)).isEqualTo("0.00004");
  }

  @Test
  void shouldFindNoDepositForAnUnknownKeyOrId() {
    // when
    var byKey = deposits.findByKey(UnassignedDeposit.keyOf("unknown", "bc1qunknown"));
    var byPublicId = deposits.findByPublicId(UUID.randomUUID());

    // then
    assertThat(byKey).isEmpty();
    assertThat(byPublicId).isEmpty();
  }

  @Test
  void shouldRefuseASecondFirstSaveOfTheSameDeposit() {
    // given
    var first = confirmingDeposit();
    deposits.save(first);
    var second = confirmingDeposit();

    // when / then
    assertThatThrownBy(() -> deposits.save(second))
      .isInstanceOf(ConcurrentChangeException.class)
      .hasMessage("The unassigned deposit %s was changed at the same moment; send the change again"
        .formatted(second.key()));
  }

  @Test
  void shouldRefuseAChangeToAVersionGoneStale() {
    // given
    var saved = deposits.save(confirmingDeposit());
    deposits.save(saved.confirmationsRose(2).unassignedDeposit());
    var stale = saved.dropped(SOME_DEPOSIT_CLOCK).unassignedDeposit();

    // when / then
    assertThatThrownBy(() -> deposits.save(stale)).isInstanceOf(ConcurrentChangeException.class);
  }

  @Test
  void shouldListTheDepositsNewestFirstSeenFirstWithTheirLastChange() {
    // given
    var returned = deposits.save(returnTriggered());
    var later = UnassignedDeposit.createNew("bc1qlater0address", unassignedSeenDeposit(0), 2,
      Clock.offset(SOME_DEPOSIT_CLOCK, Duration.ofMinutes(1))).unassignedDeposit();
    deposits.save(later);

    // when
    var firstPage = deposits.findAll(new ListUnassignedDepositsQuery(0, 1));
    var secondPage = deposits.findAll(new ListUnassignedDepositsQuery(1, 1));

    // then
    assertThat(firstPage.total()).isEqualTo(2);
    assertThat(secondPage.items()).containsExactly(new UnassignedDepositSummary(returned.publicId(),
      returned.transferId(), returned.depositAddress(), returned.transactionHash(), returned.amount(),
      returned.confirmations(), returned.requiredConfirmations(), UnassignedDeposit.Status.RETURN_TRIGGERED,
      SOME_DEPOSIT_TIME, null, returned.statusHistory().getLast().changedAt().toInstant(), returned.depositReturn()));
    assertThat(firstPage.items()).extracting(UnassignedDepositSummary::publicId).containsExactly(later.publicId());
  }
}
