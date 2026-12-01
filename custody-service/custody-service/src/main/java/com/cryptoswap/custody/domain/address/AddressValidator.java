package com.cryptoswap.custody.domain.address;

import static com.cryptoswap.custody.domain.address.AddressRefusalReason.NOT_VALID_ON_NETWORK;
import static com.cryptoswap.custody.domain.address.AddressRefusalReason.WRONG_FORMAT;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.wallet.Wallet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Checks the address's shape for the Asset's network and any checksum the custody vendor does
// not check, then asks the vendor about the addresses that pass, so a typo is explained without a
// vendor call.
@Slf4j
@Service
@RequiredArgsConstructor
public class AddressValidator {

  private final Wallet wallet;

  public AddressValidation validate(Asset asset, String address) {
    var network = asset.network();
    var format = AddressFormat.of(network);
    if (!format.matches(address)) {
      log.info("Address refused asset={} network={} reason={}", asset, network, WRONG_FORMAT);
      return AddressValidation.refused(asset, address, WRONG_FORMAT,
        "This address does not have the %s format: %s.".formatted(network.displayName(), format.description()));
    }
    if (!format.checksumHolds(address) || !wallet.isValidAddress(asset, address)) {
      log.info("Address refused asset={} network={} reason={}", asset, network, NOT_VALID_ON_NETWORK);
      return AddressValidation.refused(asset, address, NOT_VALID_ON_NETWORK,
        "This address is not a valid %s address. Check it for a mistyped or missing character."
          .formatted(network.displayName()));
    }
    return AddressValidation.valid(asset, address);
  }
}
