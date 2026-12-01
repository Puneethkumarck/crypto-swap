package com.cryptoswap.custody.infrastructure.db.transfer;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLE_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SENT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.completedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.failedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.newTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.requestTransferBuilder;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.returnRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.exceptions.TransferRaceException;
import com.cryptoswap.custody.domain.transfer.TransferRepository;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.fixtures.DepositFixtures;
import tools.jackson.databind.ObjectMapper;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
}
