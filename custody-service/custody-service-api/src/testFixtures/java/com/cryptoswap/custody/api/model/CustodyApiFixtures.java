package com.cryptoswap.custody.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.Builder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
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
  public static final String SOME_VENUE_ADDRESS = "0x8894E0a0c962CB723c1976a4421c95949bE2D4E3";

  public static final RequestTransferCommand SWEEP_ETH_COMMAND = requestTransferCommandBuilder().build();
  public static final ReleaseDepositAddressCommand RELEASE_COMMAND = new ReleaseDepositAddressCommand(SOME_EXCHANGE_ID);

  @Builder(builderMethodName = "newRequestTransferCommand", builderClassName = "RequestTransferCommandBuilder")
  private static RequestTransferCommand requestTransferCommand(String idempotencyReference, TransferPurpose purpose,
    @Nullable UUID exchangeId, AssetCode asset, BigDecimal amount, @Nullable String destinationAddress,
    @Nullable String depositTransferId, @Nullable String depositAddress) {
    return new RequestTransferCommand(idempotencyReference, purpose, exchangeId, asset, amount, destinationAddress,
      depositTransferId, depositAddress);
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
}
