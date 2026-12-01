package com.cryptoswap.custody.domain.deposit.model.core;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;

// What a transfer adds to one address of our wallet, in the Asset actually received.
public record Credit(String address, CryptoAmount amount) {
}
