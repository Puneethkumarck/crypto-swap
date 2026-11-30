package com.cryptoswap.custody.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.util.UUID;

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
}
