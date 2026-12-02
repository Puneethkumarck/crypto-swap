package com.cryptoswap.exchange.domain.exchange.model.core;

// custody-service's judgement of an address for an Asset.
public enum AddressVerdict {
  VALID,
  // Not shaped as an address on the Asset's network.
  WRONG_FORMAT,
  // Shaped right but not valid on the network, for example a bad checksum.
  NOT_VALID_ON_NETWORK
}
