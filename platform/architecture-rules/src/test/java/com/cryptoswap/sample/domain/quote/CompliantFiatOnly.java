package com.cryptoswap.sample.domain.quote;

import com.cryptoswap.sample.domain.common.model.Money;

import com.neovisionaries.i18n.CurrencyCode;

public record CompliantFiatOnly(Money fee, CurrencyCode settledIn) {
}
