package com.cryptoswap.exchange.infrastructure.client.custody;

import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import com.cryptoswap.custody.client.CustodyServiceClient;
import com.cryptoswap.custody.client.CustodyServiceUnavailableException;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.exchange.domain.exchange.AddressValidator;
import com.cryptoswap.exchange.domain.exchange.DepositAddressProvider;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.infrastructure.client.BrokenOffAnswers;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// custody-service's address validation and Deposit Address assignment, through custody-service-client.
// Nothing is retried here: the Guest retries the creation with the same key, and the assignment is
// idempotent on the Exchange ID. custody-service unavailable, or its custody vendor, is a 503 the Guest
// may retry; any other refusal or an answer that cannot be used is our fault, a sanitised 500
// (ADR-0019, #80).
@Component
@RequiredArgsConstructor
class CustodyServiceAddressAdapter implements AddressValidator, DepositAddressProvider {

  static final String SERVICE = "custody-service";
  private static final int SERVER_ERROR = 500;

  private final CustodyServiceClient custodyServiceClient;

  @Override
  public AddressVerdict validate(Asset asset, String address) {
    var answer = call(() -> custodyServiceClient.validateAddress(new ValidateAddressRequest(codeOf(asset), address)));
    if (answer.valid()) {
      return AddressVerdict.VALID;
    }
    return verdictOf(answer.reason());
  }

  // custody-service's empty pool (409 CSW-CUS-0002) is the one refusal the Guest is told about (#46); any other
  // stays ours, a sanitised 500.
  @Override
  public String assign(UUID exchangeId, Asset asset) {
    DepositAddressResponse answer;
    try {
      answer = call(() -> custodyServiceClient.assignDepositAddress(exchangeId,
        new AssignDepositAddressRequest(codeOf(asset))));
    } catch (com.cryptoswap.custody.client.DepositAddressPoolEmptyException e) {
      throw DepositAddressPoolEmptyException.forAsset(asset, e);
    }
    if (!exchangeId.equals(answer.exchangeId()) || answer.asset() != codeOf(asset) || answer.address() == null
      || answer.address().isBlank()) {
      throw DependencyRefusedException.unusableAnswer(SERVICE,
        "a Deposit Address for another Exchange or Asset, or none", null);
    }
    return answer.address();
  }

  static AssetCode codeOf(Asset asset) {
    return switch (asset) {
      case BTC -> AssetCode.BTC;
      case ETH -> AssetCode.ETH;
      case USDT -> AssetCode.USDT_ERC20;
      case USDC -> AssetCode.USDC_ERC20;
    };
  }

  private static AddressVerdict verdictOf(@Nullable AddressRefusalReason reason) {
    if (reason == null) {
      throw DependencyRefusedException.unusableAnswer(SERVICE, "an invalid address with no reason", null);
    }
    return switch (reason) {
      case WRONG_FORMAT -> AddressVerdict.WRONG_FORMAT;
      case NOT_VALID_ON_NETWORK -> AddressVerdict.NOT_VALID_ON_NETWORK;
    };
  }

  // A FeignException with no status got no answer at all, and neither did one whose body broke off for
  // an I/O failure after the headers (a reset, a broken chunk or a read timeout): Feign gives it the
  // status of the headers that came. Any other with a status is an answer, whatever its type.
  private static <T> T call(Supplier<T> request) {
    try {
      return request.get();
    } catch (CustodyServiceUnavailableException e) {
      throw DependencyUnavailableException.vendorUnavailable(SERVICE, e);
    } catch (FeignException e) {
      if (BrokenOffAnswers.brokenOff(e)) {
        throw DependencyUnavailableException.of(SERVICE, 0, e);
      }
      var status = e.status();
      if (status <= 0 || status >= SERVER_ERROR) {
        throw DependencyUnavailableException.of(SERVICE, status, e);
      }
      throw DependencyRefusedException.refused(SERVICE, status, null, e);
    }
  }
}
