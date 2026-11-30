package com.cryptoswap.sample.domain.quote;

import com.cryptoswap.sample.domain.common.model.CryptoAmount;

import com.neovisionaries.i18n.CurrencyCode;

public record ViolatingCryptoAmountWithCurrencyCode(CryptoAmount amount, CurrencyCode quotedIn) {
}
