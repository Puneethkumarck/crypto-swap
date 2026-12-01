package com.cryptoswap.ledger.api.model;

import java.math.BigDecimal;

// The balance of one account in one Asset, on the account's normal side and scaled to the Asset's decimals.
public record AccountBalanceResponse(Account account, Asset asset, BigDecimal balance) {
}
