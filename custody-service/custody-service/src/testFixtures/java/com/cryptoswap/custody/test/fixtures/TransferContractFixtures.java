package com.cryptoswap.custody.test.fixtures;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SEND_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_VENDOR_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_PASSPHRASE;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.custody.test.stubs.bitgo.SendCoinsCall;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@NoArgsConstructor(access = PRIVATE)
public final class TransferContractFixtures {

  public static final String SWEEP_AMOUNT_WEI = "500000000000000000";

  public static RequestTransferCommand sweepCommand(UUID exchangeId) {
    return requestTransferCommandBuilder().idempotencyReference("sweep-" + exchangeId).exchangeId(exchangeId)
      .destinationAddress(VENUE_ADDRESS).build();
  }

  public static SendCoinsCall ethSweepCall() {
    return new SendCoinsCall(ETH_COIN, ETH_WALLET_ID, VENUE_ADDRESS, SWEEP_AMOUNT_WEI, ETH_PASSPHRASE, null);
  }

  public static TransferSettledEvent completedEvent(RequestTransferCommand command, AssetCode feeAsset,
    @Nullable String destination, BigDecimal fee) {
    return new TransferSettledEvent(UUID.randomUUID(), command.idempotencyReference(), command.purpose(),
      command.exchangeId(), command.asset(), command.amount(), destination, command.depositTransferId(),
      command.depositAddress(), TransferOutcome.COMPLETED, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, fee, feeAsset,
      null, Instant.EPOCH);
  }

  public static TransferSettledEvent failedEvent(RequestTransferCommand command, String reason) {
    return new TransferSettledEvent(UUID.randomUUID(), command.idempotencyReference(), command.purpose(),
      command.exchangeId(), command.asset(), command.amount(), command.destinationAddress(),
      command.depositTransferId(), command.depositAddress(), TransferOutcome.FAILED, null, null, null, null, reason,
      Instant.EPOCH);
  }

  public static TransferSettledEvent failedOnChainEvent(RequestTransferCommand command, AssetCode feeAsset,
    BigDecimal fee) {
    return new TransferSettledEvent(UUID.randomUUID(), command.idempotencyReference(), command.purpose(),
      command.exchangeId(), command.asset(), command.amount(), command.destinationAddress(),
      command.depositTransferId(), command.depositAddress(), TransferOutcome.FAILED, SOME_VENDOR_TRANSFER_ID,
      SOME_SEND_HASH, fee, feeAsset, "The custody vendor reports the send as failed", Instant.EPOCH);
  }

  public static TransferSettledEvent withVendorTransfer(TransferSettledEvent event, String vendorTransferId) {
    return new TransferSettledEvent(event.transferId(), event.idempotencyReference(), event.purpose(),
      event.exchangeId(), event.asset(), event.amount(), event.destinationAddress(), event.depositTransferId(),
      event.depositAddress(), event.outcome(), vendorTransferId, event.transactionHash(), event.networkFee(),
      event.networkFeeAsset(), event.failureReason(), event.settledAt());
  }

  public static TransferSettledEvent withVendorTransfer(TransferSettledEvent event, String vendorTransferId,
    String transactionHash) {
    return new TransferSettledEvent(event.transferId(), event.idempotencyReference(), event.purpose(),
      event.exchangeId(), event.asset(), event.amount(), event.destinationAddress(), event.depositTransferId(),
      event.depositAddress(), event.outcome(), vendorTransferId, transactionHash, event.networkFee(),
      event.networkFeeAsset(), event.failureReason(), event.settledAt());
  }

  public static TransferSettledEvent withTransferId(TransferSettledEvent event, UUID transferId) {
    return new TransferSettledEvent(transferId, event.idempotencyReference(), event.purpose(), event.exchangeId(),
      event.asset(), event.amount(), event.destinationAddress(), event.depositTransferId(), event.depositAddress(),
      event.outcome(), event.vendorTransferId(), event.transactionHash(), event.networkFee(), event.networkFeeAsset(),
      event.failureReason(), event.settledAt());
  }
}
