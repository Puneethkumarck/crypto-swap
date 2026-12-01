package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.cryptoswap.custody.application.config.BitGoProperties;
import com.cryptoswap.custody.application.config.BitGoProperties.BitGoWallet;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import feign.FeignException;
import feign.RetryableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// Translates between our Wallet interface and BitGo Express; nothing else (ADR-0004).
// Every failure is logged at ERROR (ADR-0019): a 4xx refuses our own configuration and is
// logged with BitGo's answer; a 5xx, a timeout or an unreachable BitGo means it is unavailable,
// and an answer that cannot be read means it is broken. No log names the access token.
@Slf4j
@Component
@RequiredArgsConstructor
public class BitGoWalletAdapter implements Wallet {

  static final String ADDRESS_LABEL = "crypto-swap deposit address";

  private final BitGoFeignClient client;
  private final BitGoProperties properties;

  @Override
  public String issueDepositAddress(Asset asset) {
    var wallet = walletOf(asset);
    BitGoAddressResponse response;
    try {
      response = client.createAddress(wallet.coin(), wallet.walletId(), new BitGoCreateAddressRequest(ADDRESS_LABEL));
    } catch (FeignException.FeignClientException e) {
      log.error("BitGo refused to issue an address asset={} coin={} status={} answer={}", asset, wallet.coin(),
        e.status(), e.contentUTF8());
      throw WalletClientException.whileIssuingAddress(asset, e);
    } catch (FeignException e) {
      if (isUnavailable(e)) {
        log.error("BitGo failed to issue an address asset={} coin={} status={}", asset, wallet.coin(), e.status());
        throw WalletServerException.whileIssuingAddress(asset, e);
      }
      log.error("BitGo sent an unreadable answer to an address request asset={} coin={} status={}", asset,
        wallet.coin(), e.status());
      throw WalletResponseException.unreadableAnswer("an issue for " + asset, e);
    }
    var address = response == null ? null : response.address();
    if (address == null || address.isBlank()) {
      log.error("BitGo answered an address request without an address asset={} coin={}", asset, wallet.coin());
      throw WalletResponseException.unexpectedResponse("no address for " + asset);
    }
    return address;
  }

  @Override
  public boolean isValidAddress(Asset asset, String address) {
    var coin = walletOf(asset).coin();
    BitGoVerifyAddressResponse response;
    try {
      response = client.verifyAddress(coin, new BitGoVerifyAddressRequest(address));
    } catch (FeignException.FeignClientException e) {
      log.error("BitGo refused to verify an address asset={} coin={} status={} answer={}", asset, coin, e.status(),
        e.contentUTF8());
      throw WalletClientException.whileVerifyingAddress(asset, e);
    } catch (FeignException e) {
      if (isUnavailable(e)) {
        log.error("BitGo failed to verify an address asset={} coin={} status={}", asset, coin, e.status());
        throw WalletServerException.whileVerifyingAddress(asset, e);
      }
      log.error("BitGo sent an unreadable answer to an address check asset={} coin={} status={}", asset, coin,
        e.status());
      throw WalletResponseException.unreadableAnswer("a check for " + asset, e);
    }
    var valid = response == null ? null : response.isValid();
    if (valid == null) {
      log.error("BitGo answered an address check without isValid asset={} coin={}", asset, coin);
      throw WalletResponseException.unexpectedResponse("no isValid for " + asset);
    }
    return valid;
  }

  // ADR-0019: BitGo is unavailable when it timed out or could not be reached (Feign's
  // RetryableException, raised for any I/O failure) or answered 5xx. Anything else that is not a
  // 4xx (a 2xx body that cannot be read, a 3xx) is a broken answer.
  private static boolean isUnavailable(FeignException e) {
    return e instanceof RetryableException || e instanceof FeignException.FeignServerException;
  }

  private BitGoWallet walletOf(Asset asset) {
    var wallet = properties.wallets().get(asset);
    if (wallet == null) {
      throw new IllegalStateException("No BitGo wallet is configured for " + asset);
    }
    return wallet;
  }
}
