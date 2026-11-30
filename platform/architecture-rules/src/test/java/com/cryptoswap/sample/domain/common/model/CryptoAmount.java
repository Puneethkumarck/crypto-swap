package com.cryptoswap.sample.domain.common.model;

import java.math.BigDecimal;

public record CryptoAmount(BigDecimal value, Asset asset) {
}
