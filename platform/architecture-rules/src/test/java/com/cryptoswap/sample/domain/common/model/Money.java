package com.cryptoswap.sample.domain.common.model;

import com.neovisionaries.i18n.CurrencyCode;

import java.math.BigDecimal;

public record Money(BigDecimal value, CurrencyCode currency) {
}
