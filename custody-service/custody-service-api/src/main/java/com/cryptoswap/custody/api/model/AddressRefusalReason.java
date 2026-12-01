package com.cryptoswap.custody.api.model;

public enum AddressRefusalReason {
  // The address does not have the shape of an address on the Asset's network.
  WRONG_FORMAT,
  // The address has the right shape but is not valid on the network, for example a bad checksum.
  NOT_VALID_ON_NETWORK
}
