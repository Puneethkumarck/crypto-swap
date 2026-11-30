package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.cryptoswap.custody.application.config.BitGoProperties;
import com.cryptoswap.custody.application.config.BitGoProperties.BitGoWallet;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.WalletUnavailableException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// Translates between our Wallet interface and BitGo Express; nothing else (ADR-0004).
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
    } catch (FeignException e) {
      log.error("BitGo did not issue a {} address: status {}", asset, e.status());
      throw WalletUnavailableException.whileIssuingAddress(asset, e);
    }
    var address = response == null ? null : response.address();
    if (address == null || address.isBlank()) {
      log.error("BitGo answered a {} address request without an address", asset);
      throw WalletUnavailableException.whileIssuingAddress(asset, new IllegalStateException("No address returned"));
    }
    return address;
  }

  @Override
  public boolean isValidAddress(Asset asset, String address) {
    BitGoVerifyAddressResponse response;
    try {
      response = client.verifyAddress(walletOf(asset).coin(), new BitGoVerifyAddressRequest(address));
    } catch (FeignException e) {
      log.error("BitGo did not verify a {} address: status {}", asset, e.status());
      throw WalletUnavailableException.whileVerifyingAddress(asset, e);
    }
    var valid = response == null ? null : response.isValid();
    if (valid == null) {
      log.error("BitGo answered a {} address check without isValid", asset);
      throw WalletUnavailableException.whileVerifyingAddress(asset, new IllegalStateException("No isValid returned"));
    }
    return valid;
  }

  private BitGoWallet walletOf(Asset asset) {
    var wallet = properties.wallets().get(asset);
    if (wallet == null) {
      throw new IllegalStateException("No BitGo wallet is configured for " + asset);
    }
    return wallet;
  }
}
