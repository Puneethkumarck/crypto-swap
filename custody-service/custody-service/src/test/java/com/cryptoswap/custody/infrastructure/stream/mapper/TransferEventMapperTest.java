package com.cryptoswap.custody.infrastructure.stream.mapper;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CONFIRMED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLE_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_REFUSAL;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SEND_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_VENDOR_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.completedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.newTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.returnRequest;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
import com.cryptoswap.custody.test.fixtures.DepositFixtures;
import java.math.BigDecimal;
import java.util.Objects;
import org.junit.jupiter.api.Test;

class TransferEventMapperTest {

  private final TransferEventMapper mapper = new TransferEventMapperImpl();

  @Test
  void shouldCarryACompletedTransferIntoTheContract() {
    // given
    var transfer = completedTransfer(SWEEP_REQUEST);
    var event = TransferSettled.of(transfer);
    var expected = new TransferSettledEvent(transfer.publicId(), SWEEP_REQUEST.idempotencyReference(),
      TransferPurpose.SWEEP_TO_VENUE, SOME_EXCHANGE_ID, AssetCode.ETH, new BigDecimal("0.5"), VENUE_ADDRESS, null,
      null, TransferOutcome.COMPLETED, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, new BigDecimal("0.00042"),
      AssetCode.ETH, null, CONFIRMED_AT);

    // when
    var actual = mapper.toEvent(event);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldCarryAFailedReturnIntoTheContract() {
    // given
    var transfer = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS)).fail(SOME_REFUSAL, SETTLE_CLOCK);
    var event = (TransferSettled) Objects.requireNonNull(transfer.event());
    var expected = new TransferSettledEvent(transfer.transfer().publicId(),
      "return-" + DepositFixtures.SOME_TRANSFER_ID, TransferPurpose.RETURN_DEPOSIT, null, AssetCode.ETH,
      new BigDecimal("0.4"), VENUE_ADDRESS, DepositFixtures.SOME_TRANSFER_ID, SOME_ETH_ADDRESS,
      TransferOutcome.FAILED, null, null, null, null, SOME_REFUSAL, SETTLED_AT);

    // when
    var actual = mapper.toEvent(event);

    // then
    assertThat(actual).isEqualTo(expected);
  }
}
