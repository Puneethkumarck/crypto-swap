package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import lombok.NoArgsConstructor;
import java.util.Map;

// What exchange-service sends custody-service for CREATE_EXCHANGE, and what custody-service answers.
@NoArgsConstructor(access = PRIVATE)
public final class CustodyServiceFixtures {

  // The Recipient Address receives ETH; the Refund Address takes back BTC.
  public static final ValidateAddressRequest VALIDATE_RECIPIENT = new ValidateAddressRequest(AssetCode.ETH,
    SOME_RECIPIENT_ADDRESS);
  public static final ValidateAddressRequest VALIDATE_REFUND = new ValidateAddressRequest(AssetCode.BTC,
    SOME_REFUND_ADDRESS);

  // custody-service finds the address valid.
  public static AddressValidationResponse valid(ValidateAddressRequest request) {
    return new AddressValidationResponse(request.asset(), request.address(), true, null, null);
  }

  // A custody-service error body whose message is its reason phrase.
  public static ApiError custodyApiError(String code, String status) {
    return new ApiError(code, status, status, new ApiError.Detail("https://errors.test/custody/" + code, Map.of()));
  }
}
