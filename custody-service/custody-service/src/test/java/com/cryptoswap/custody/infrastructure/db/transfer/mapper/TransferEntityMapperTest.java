package com.cryptoswap.custody.infrastructure.db.transfer.mapper;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CONFIRMED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CONFIRM_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.REQUESTED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLE_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_REFUSAL;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SENT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SWEEP_REQUEST;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.acceptedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.attemptedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.completedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.failedOnChainTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.failedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.newTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.returnRequest;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.common.model.UserDetails;
import com.cryptoswap.custody.domain.transfer.model.core.SentTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
import com.cryptoswap.custody.infrastructure.db.transfer.TransferEntity;
import com.cryptoswap.custody.infrastructure.db.transfer.TransferStatusHistoryEmbeddable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;

class TransferEntityMapperTest {

  private final TransferEntityMapper mapper = Mappers.getMapper(TransferEntityMapper.class);

  @Test
  void shouldStoreEachFieldWithTheAmountsSplitAndTheCurrentStatus() {
    // given
    var transfer = completedTransfer(SWEEP_REQUEST);
    var expected = new TransferEntity();
    expected.setId(transfer.id());
    expected.setPublicId(transfer.publicId());
    expected.setIdempotencyReference(SWEEP_REQUEST.idempotencyReference());
    expected.setPurpose(TransferPurpose.SWEEP_TO_VENUE);
    expected.setExchangeId(SOME_EXCHANGE_ID);
    expected.setAsset(Asset.ETH);
    expected.setAmount(new BigDecimal("0.5"));
    expected.setDestinationAddress(VENUE_ADDRESS);
    expected.setStatus(Transfer.Status.CONFIRMATION_COMPLETED);
    expected.setRequestedAt(REQUESTED_AT);
    expected.setVendorTransferId(SOME_SENT.vendorTransferId());
    expected.setTransactionHash(SOME_SENT.transactionHash());
    expected.setSentToAddress(VENUE_ADDRESS);
    expected.setNetworkFee(new BigDecimal("0.00042"));
    expected.setNetworkFeeAsset(Asset.ETH);
    expected.setAcceptedAt(SETTLED_AT);
    expected.setSettledAt(CONFIRMED_AT);
    expected.setStatusHistory(List.of(
      history(Transfer.Status.SEND_TRIGGERED, REQUESTED_AT, null),
      history(Transfer.Status.SEND_COMPLETED, SETTLED_AT, null),
      history(Transfer.Status.CONFIRMATION_COMPLETED, CONFIRMED_AT, null)));

    // when
    var actual = mapper.toEntity(transfer);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @ParameterizedTest
  @MethodSource("transfersInEachState")
  void shouldReadBackWhatItWrote(Transfer transfer) {
    // when
    var actual = mapper.toDomain(mapper.toEntity(transfer));

    // then
    assertThat(actual).isEqualTo(transfer);
  }

  private static Stream<Arguments> transfersInEachState() {
    var returned = returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS);
    var withoutFee = new SentTransfer(SOME_SENT.vendorTransferId(), SOME_SENT.transactionHash(), VENUE_ADDRESS, null,
      true);
    return Stream.of(
      Arguments.of(newTransfer(SWEEP_REQUEST)),
      Arguments.of(attemptedTransfer(returned).holdDeposit().transfer()),
      Arguments.of(acceptedTransfer(SWEEP_REQUEST)),
      Arguments.of(acceptedTransfer(SWEEP_REQUEST).markOverdueAlerted(CONFIRM_CLOCK).transfer()),
      Arguments.of(completedTransfer(SWEEP_REQUEST)),
      Arguments.of(newTransfer(SWEEP_REQUEST).report(withoutFee, SETTLE_CLOCK).transfer()),
      Arguments.of(failedTransfer(returned)),
      Arguments.of(failedOnChainTransfer(returned)));
  }

  @Test
  void shouldReadAStoredFeeWithoutTheColumnsTrailingZeros() {
    // given
    var entity = mapper.toEntity(completedTransfer(SWEEP_REQUEST));
    entity.setNetworkFee(new BigDecimal("0.000420000000000000"));

    // when
    var actual = mapper.toDomain(entity);

    // then
    assertThat(actual.networkFee()).isEqualTo(CryptoAmount.of("0.00042", Asset.ETH));
  }

  @Test
  void shouldKeepTheReasonOfAFailureInItsHistory() {
    // given
    var failed = failedTransfer(SWEEP_REQUEST);

    // when
    var actual = mapper.toEntity(failed).getStatusHistory();

    // then
    assertThat(actual).usingRecursiveFieldByFieldElementComparator().containsExactly(
      history(Transfer.Status.SEND_TRIGGERED, REQUESTED_AT, null),
      history(Transfer.Status.SEND_FAILED, SETTLED_AT, SOME_REFUSAL));
  }

  private static TransferStatusHistoryEmbeddable history(Transfer.Status status, Instant at, String reason) {
    var row = new TransferStatusHistoryEmbeddable();
    row.setStatus(status);
    row.setChangedAt(at);
    row.setChangedBy(UserDetails.SYSTEM_USER.name());
    row.setReason(reason);
    return row;
  }
}
