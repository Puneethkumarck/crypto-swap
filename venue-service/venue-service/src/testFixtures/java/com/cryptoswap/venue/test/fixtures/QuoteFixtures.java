package com.cryptoswap.venue.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.quote.model.core.VenueMarket;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

@NoArgsConstructor(access = PRIVATE)
public final class QuoteFixtures {

  public static final BigDecimal SOME_TAKER_FEE_RATE = new BigDecimal("0.001");

  // BTCUSDT as Binance listed it on 2026-11-30, at a price of 50000.
  public static final VenueMarket BTC_USDT_MARKET = venueMarket(Asset.BTC, Asset.USDT, "50000.00000000", "0.00001000",
    "9000.00000000", "5.00000000", "9000000.00000000");

  public static final VenueMarket HALTED_BTC_USDT_MARKET = new VenueMarket(Asset.BTC, Asset.USDT, false,
    BTC_USDT_MARKET.lastPrice(), BTC_USDT_MARKET.minQuantity(), BTC_USDT_MARKET.maxQuantity(),
    BTC_USDT_MARKET.minNotional(), BTC_USDT_MARKET.maxNotional(), SOME_TAKER_FEE_RATE);

  public static final VenueMarket ETH_USDC_MARKET = new VenueMarket(Asset.ETH, Asset.USDC, true,
    new BigDecimal("3000"), cryptoAmount("0.0001", Asset.ETH), cryptoAmount("9000", Asset.ETH),
    cryptoAmount("5", Asset.USDC), cryptoAmount("9000000", Asset.USDC), new BigDecimal("0.00075"));

  // A trading market with the taker fee rate of SOME_TAKER_FEE_RATE.
  public static VenueMarket venueMarket(Asset base, Asset quote, String lastPrice, String minQuantity,
    String maxQuantity, String minNotional, String maxNotional) {
    return new VenueMarket(base, quote, true, new BigDecimal(lastPrice), cryptoAmount(minQuantity, base),
      cryptoAmount(maxQuantity, base), cryptoAmount(minNotional, quote), cryptoAmount(maxNotional, quote),
      SOME_TAKER_FEE_RATE);
  }

  public static CryptoAmount cryptoAmount(String value, Asset asset) {
    return new CryptoAmount(new BigDecimal(value), asset);
  }
}
