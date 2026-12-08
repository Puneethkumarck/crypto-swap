package com.cryptoswap.ledger.api.model;

import java.math.BigDecimal;

public record AccountBalanceResponse(Account account, Asset asset, BigDecimal balance) {
}
