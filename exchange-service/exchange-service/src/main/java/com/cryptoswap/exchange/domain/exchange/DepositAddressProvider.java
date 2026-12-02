package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.util.UUID;

// Assigns a Deposit Address for the Asset a Guest sends (custody-service, ADR-0010). Idempotent on
// the Exchange ID: asking again returns the same address.
public interface DepositAddressProvider {

  String assign(UUID exchangeId, Asset asset);
}
