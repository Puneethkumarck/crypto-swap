package com.cryptoswap.custody.domain.deposit.model.core;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;

public record Credit(String address, CryptoAmount amount) {
}
