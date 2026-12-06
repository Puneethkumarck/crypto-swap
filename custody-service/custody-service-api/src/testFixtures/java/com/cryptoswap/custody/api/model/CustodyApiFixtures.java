package com.cryptoswap.custody.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.Builder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// Contract values shared by custody-service's tests and its consumers' tests.
@NoArgsConstructor(access = PRIVATE)
public final class CustodyApiFixtures {

  public static final UUID SOME_EXCHANGE_ID = UUID.fromString("6f1c1b0e-8d0e-4a8a-9a57-3f6b1e2c4d5a");
  public static final String SOME_ETH_ADDRESS = "0x742d35Cc6634C0532925a3b844Bc454e4438f44e";
  public static final String SOME_BTC_ADDRESS = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa";

  public static final AssignDepositAddressRequest ASSIGN_ETH_REQUEST = new AssignDepositAddressRequest(AssetCode.ETH);
  public static final DepositAddressResponse SOME_ETH_DEPOSIT_ADDRESS = new DepositAddressResponse(SOME_EXCHANGE_ID,
    AssetCode.ETH, SOME_ETH_ADDRESS);
  public static final ValidateAddressRequest VALIDATE_ETH_ADDRESS_FOR_BTC = new ValidateAddressRequest(AssetCode.BTC,
    SOME_ETH_ADDRESS);

  public static final String SOME_TRANSFER_REFERENCE = "sweep-6f1c1b0e";
  public static final String SOME_VENUE_ADDRESS = "0x52908400098527886E0F7030069857D2E4169EE7";

  public static final RequestTransferCommand SWEEP_ETH_COMMAND = requestTransferCommandBuilder().build();
  public static final ReleaseDepositAddressCommand RELEASE_COMMAND = releaseDepositAddressCommand(SOME_EXCHANGE_ID);

  // The release of the Deposit Address the given Exchange holds, as exchange-service publishes it (#33).
  public static ReleaseDepositAddressCommand releaseDepositAddressCommand(UUID exchangeId) {
    return new ReleaseDepositAddressCommand(exchangeId);
  }

  @Builder(builderMethodName = "newRequestTransferCommand", builderClassName = "RequestTransferCommandBuilder")
  private static RequestTransferCommand requestTransferCommand(String idempotencyReference, TransferPurpose purpose,
    @Nullable UUID exchangeId, AssetCode asset, BigDecimal amount, @Nullable String destinationAddress,
    @Nullable String depositTransferId, @Nullable String depositAddress) {
    return new RequestTransferCommand(idempotencyReference, purpose, exchangeId, asset, amount, destinationAddress,
      depositTransferId, depositAddress);
  }

  public static final Instant SOME_SETTLED_AT = Instant.parse("2026-12-02T12:00:00Z");
  public static final UUID SOME_TRANSFER_ID = UUID.fromString("9a3e5c71-2b4d-4e6f-8a1b-3c5d7e9f0a2b");
  public static final String SOME_VENDOR_TRANSFER_ID = "6560c5f2d6b8a90007a1b2c3";

  // custody-service's completed result for the request: confirmed on chain with the hash, and the network fee in its
  // Asset. A consumer's test leaves a field out to see a result that breaks the contract.
  public static TransferSettledEvent completed(RequestTransferCommand request, @Nullable String transactionHash,
    @Nullable BigDecimal networkFee, @Nullable AssetCode networkFeeAsset) {
    return new TransferSettledEvent(SOME_TRANSFER_ID, request.idempotencyReference(), request.purpose(),
      request.exchangeId(), request.asset(), request.amount(), request.destinationAddress(),
      request.depositTransferId(), request.depositAddress(), TransferOutcome.COMPLETED, SOME_VENDOR_TRANSFER_ID,
      transactionHash, networkFee, networkFeeAsset, null, SOME_SETTLED_AT);
  }

  // custody-service's failed result for a request nothing was sent for.
  public static TransferSettledEvent failed(RequestTransferCommand request, String failureReason) {
    return new TransferSettledEvent(SOME_TRANSFER_ID, request.idempotencyReference(), request.purpose(),
      request.exchangeId(), request.asset(), request.amount(), request.destinationAddress(),
      request.depositTransferId(), request.depositAddress(), TransferOutcome.FAILED, null, null, null, null,
      failureReason, SOME_SETTLED_AT);
  }

  // A sweep of 0.5 ETH to the Venue; tests change what matters to them.
  public static RequestTransferCommandBuilder requestTransferCommandBuilder() {
    return newRequestTransferCommand()
      .idempotencyReference(SOME_TRANSFER_REFERENCE)
      .purpose(TransferPurpose.SWEEP_TO_VENUE)
      .exchangeId(SOME_EXCHANGE_ID)
      .asset(AssetCode.ETH)
      .amount(new BigDecimal("0.5"))
      .destinationAddress(SOME_VENUE_ADDRESS);
  }

  // custody-service's result for a transfer it was asked for: completed with this hash and network fee, in the fee's
  // Asset, or failed with this reason and no hash.
  public static TransferSettledEvent transferSettled(RequestTransferCommand command, TransferOutcome outcome,
    @Nullable String transactionHash, @Nullable BigDecimal networkFee, @Nullable AssetCode networkFeeAsset,
    @Nullable String failureReason, Instant settledAt) {
    return new TransferSettledEvent(UUID.randomUUID(), command.idempotencyReference(), command.purpose(),
      command.exchangeId(), command.asset(), command.amount(), command.destinationAddress(),
      command.depositTransferId(), command.depositAddress(), outcome, null, transactionHash, networkFee,
      networkFeeAsset, failureReason, settledAt);
  }

  // custody-service's notification of a deposit to an address no Exchange holds: no Exchange ID.
  public static DepositNotification unassignedDepositNotification(String depositAddress, String transferId,
    String transactionHash, int confirmations, AssetCode asset, String amount, Instant firstSeenAt) {
    return new DepositNotification(null, depositAddress, transferId, transactionHash, confirmations, asset,
      new BigDecimal(amount), firstSeenAt);
  }
}
