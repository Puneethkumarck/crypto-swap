package com.cryptoswap.custody.infrastructure.db.transfer;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_DURATION;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLE_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_REFUSAL;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SENT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.attemptedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.completedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.failedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.newTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.requestTransferBuilder;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.returnRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.exceptions.DepositReturnedException;
import com.cryptoswap.custody.domain.exceptions.TransferRaceException;
import com.cryptoswap.custody.domain.transfer.TransferRepository;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.fixtures.DepositFixtures;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

// Each test rolls back.
@Transactional
class TransferRepositoryAdapterIntegrationTest extends FullContextIntegrationTest {

  private final TransferRepository transfers;
  private final JdbcTemplate jdbcTemplate;

  @Autowired
  TransferRepositoryAdapterIntegrationTest(ObjectMapper objectMapper, TransferRepository transfers,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper);
    this.transfers = transfers;
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void startEmpty() {
    jdbcTemplate.update("DELETE FROM transfer");
  }

  @Test
  void shouldReadBackATransferInFlightByItsReference() {
    // given
    var saved = transfers.save(newTransfer(requestTransferBuilder()
      .amount(CryptoAmount.of("0.123456789012345678", Asset.ETH)).build()));

    // when
    var actual = transfers.findByReference(SWEEP_REQUEST.idempotencyReference());

    // then
    assertThat(actual).contains(saved);
    assertThat(saved.version()).isZero();
  }

  @Test
  void shouldReadBackACompletedTransferWithItsFeeAndHistoryByItsPublicId() {
    // given
    var saved = transfers.save(completedTransfer(SWEEP_REQUEST));

    // when
    var actual = transfers.findByPublicId(saved.publicId());

    // then
    assertThat(actual).contains(saved);
  }

  @Test
  void shouldReadBackAFailedReturnWithoutAnExchange() {
    // given
    var saved = transfers.save(failedTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS)));

    // when
    var actual = transfers.findByPublicId(saved.publicId());

    // then
    assertThat(actual).contains(saved);
  }

  @Test
  void shouldReadBackAnAttemptedReturnHoldingItsDeposit() {
    // given
    var saved = transfers.save(attemptedTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS)).holdDeposit()
      .transfer());

    // when
    var actual = transfers.findByPublicId(saved.publicId());

    // then
    assertThat(actual).contains(saved);
  }

  // A delivery saves a step over the transfer as it last saved it; one another delivery changed
  // since (it took the claim once this one's ended) is refused, so the step is tried again.
  @Test
  void shouldRefuseAStepOverATransferAnotherDeliveryChangedSince() {
    // given
    var held = transfers.save(newTransfer(SWEEP_REQUEST));
    transfers.save(held.claim(CLAIM_ENDED_CLOCK, CLAIM_DURATION).transfer());
    var stale = held.recordSendAttempt(SETTLE_CLOCK, CLAIM_DURATION).transfer();

    // when / then
    assertThatThrownBy(() -> transfers.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);
  }

  @Test
  void shouldFindEveryReturnOfADepositWhateverTheAddressesLetterCase() {
    // given
    var failed = transfers.save(failedTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS)));
    var again = transfers.save(newTransfer(new RequestTransfer("return-again", TransferPurpose.RETURN_DEPOSIT, null,
      CryptoAmount.of("0.4", Asset.ETH), VENUE_ADDRESS, DepositFixtures.SOME_TRANSFER_ID, SOME_ETH_ADDRESS)));
    transfers.save(newTransfer(SWEEP_REQUEST));

    // when
    var actual = transfers.findReturnsOf(DepositFixtures.SOME_TRANSFER_ID, SOME_ETH_ADDRESS.toLowerCase(Locale.ROOT));

    // then
    assertThat(actual).containsExactlyInAnyOrder(failed, again);
  }

  @Test
  void shouldSaveAChangedTransferOverItsEarlierVersion() {
    // given
    var inFlight = transfers.save(newTransfer(SWEEP_REQUEST));
    var completed = inFlight.complete(SOME_SENT, SETTLE_CLOCK).transfer();

    // when
    var saved = transfers.save(completed);

    // then
    assertThat(transfers.findByReference(SWEEP_REQUEST.idempotencyReference())).contains(saved);
  }

  @Test
  void shouldReportASecondTransferUnderTheSameReferenceAsARace() {
    // given
    transfers.save(newTransfer(SWEEP_REQUEST));
    var second = newTransfer(SWEEP_REQUEST);

    // when / then
    assertThatThrownBy(() -> transfers.save(second))
      .isInstanceOf(TransferRaceException.class)
      .hasMessage("A transfer with reference sweep-6f1c1b0e was recorded concurrently");
  }

  @Test
  void shouldRefuseASecondReturnHoldingTheSameDeposit() {
    // given
    transfers.save(newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS)).holdDeposit().transfer());
    var second = newTransfer(new RequestTransfer("return-again", TransferPurpose.RETURN_DEPOSIT, null,
      CryptoAmount.of("0.4", Asset.ETH), VENUE_ADDRESS, DepositFixtures.SOME_TRANSFER_ID,
      SOME_ETH_ADDRESS.toLowerCase(Locale.ROOT))).holdDeposit().transfer();

    // when / then
    assertThatThrownBy(() -> transfers.save(second))
      .isInstanceOf(DepositReturnedException.class)
      .hasMessage("Deposit %s to %s is held by another return".formatted(DepositFixtures.SOME_TRANSFER_ID,
        SOME_ETH_ADDRESS.toLowerCase(Locale.ROOT)));
  }

  @Test
  void shouldLetAReturnHoldADepositAFailedReturnReleased() {
    // given
    var held = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS)).holdDeposit().transfer();
    var released = transfers.save(held.fail(SOME_REFUSAL, SETTLE_CLOCK).transfer());
    var again = newTransfer(new RequestTransfer("return-again", TransferPurpose.RETURN_DEPOSIT, null,
      CryptoAmount.of("0.4", Asset.ETH), VENUE_ADDRESS, DepositFixtures.SOME_TRANSFER_ID, SOME_ETH_ADDRESS))
      .holdDeposit().transfer();

    // when
    var saved = transfers.save(again);

    // then
    assertThat(transfers.findReturnsOf(DepositFixtures.SOME_TRANSFER_ID, SOME_ETH_ADDRESS))
      .containsExactlyInAnyOrder(released, saved);
  }

  @Test
  void shouldNotConstrainTransfersThatReturnNoDeposit() {
    // given
    var first = transfers.save(newTransfer(SWEEP_REQUEST));
    var second = newTransfer(requestTransferBuilder().idempotencyReference("sweep-again").build());

    // when
    var saved = transfers.save(second);

    // then
    assertThat(List.of(transfers.findByPublicId(first.publicId()), transfers.findByPublicId(saved.publicId())))
      .containsExactly(Optional.of(first), Optional.of(saved));
  }
}
