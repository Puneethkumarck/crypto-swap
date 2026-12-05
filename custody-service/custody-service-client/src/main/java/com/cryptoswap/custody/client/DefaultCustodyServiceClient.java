package com.cryptoswap.custody.client;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import feign.FeignException;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public class DefaultCustodyServiceClient implements CustodyServiceClient {

  // The ApiError's code field; read without a JSON library, which this module does not carry.
  private static final Pattern UNAVAILABLE_CODE = codePattern(CustodyServiceErrorCodes.CUSTODY_VENDOR_UNAVAILABLE);
  private static final Pattern POOL_EMPTY_CODE = codePattern(CustodyServiceErrorCodes.DEPOSIT_ADDRESS_POOL_EMPTY);

  private final CustodyServiceFeignClient feignClient;

  public DefaultCustodyServiceClient(CustodyServiceFeignClient feignClient) {
    this.feignClient = feignClient;
  }

  @Override
  public DepositAddressResponse assignDepositAddress(UUID exchangeId, AssignDepositAddressRequest request) {
    try {
      return call(() -> feignClient.assignDepositAddress(exchangeId, request));
    } catch (FeignException.Conflict e) {
      if (POOL_EMPTY_CODE.matcher(e.contentUTF8()).find()) {
        throw new DepositAddressPoolEmptyException(e);
      }
      throw e;
    }
  }

  @Override
  public DepositAddressPoolResponse depositAddressPool(AssetCode asset) {
    return call(() -> feignClient.depositAddressPool(asset));
  }

  @Override
  public AddressValidationResponse validateAddress(ValidateAddressRequest request) {
    return call(() -> feignClient.validateAddress(request));
  }

  @Override
  public NetworkFeeResponse estimateNetworkFee(AssetCode asset) {
    return call(() -> feignClient.estimateNetworkFee(asset));
  }

  private static Pattern codePattern(String code) {
    return Pattern.compile("\"code\"\\s*:\\s*\"" + Pattern.quote(code) + "\"");
  }

  // ADR-0019: a 503 with CSW-CUS-0006 becomes CustodyServiceUnavailableException; every other
  // refusal stays a FeignException for the consumer's adapter to translate.
  private static <T> T call(Supplier<T> request) {
    try {
      return request.get();
    } catch (FeignException.ServiceUnavailable e) {
      if (UNAVAILABLE_CODE.matcher(e.contentUTF8()).find()) {
        throw new CustodyServiceUnavailableException(e);
      }
      throw e;
    }
  }
}
