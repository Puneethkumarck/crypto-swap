# Crypto amounts are their own type beside fiat Money

The Coding Standard's `Money(BigDecimal value, CurrencyCode currency)` takes an ISO 4217 code, which has no BTC or ETH and no notion of network, and sending USDT on the wrong network loses it. Every amount in an Exchange, Estimate, Posting, Venue Order, deposit or payout is a `CryptoAmount(BigDecimal value, Asset asset)`, where `Asset` is our list of supported coins on their networks, each with its number of decimals. A `CryptoAmount` refuses more decimal places than its Asset has and refuses arithmetic across Assets; it becomes fiat only through an explicit rate. The standard's `Money` stays for figures that are genuinely fiat, such as compliance thresholds or Margin reported in a fiat currency, and architecture rules keep each type where it belongs.

## Considered Options

- **One type, `Money(BigDecimal, Asset)`**: the smallest change to the standard, but leaves no type for the fiat figures compliance and reporting will need.
- **Integer base units (satoshi, wei)**: exact by construction, but unlike the standard's `BigDecimal` and converted at every boundary; the decimal-places check gives the same exactness.
