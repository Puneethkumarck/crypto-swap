package com.cryptoswap.compliance.infrastructure.client.didit;

import com.fasterxml.jackson.annotation.JsonProperty;

record DiditWalletScreeningRequest(@JsonProperty("wallet_address") String walletAddress, String blockchain) {
}
