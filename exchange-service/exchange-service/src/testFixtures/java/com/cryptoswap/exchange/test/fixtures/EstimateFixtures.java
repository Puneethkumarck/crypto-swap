package com.cryptoswap.exchange.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import com.cryptoswap.exchange.domain.estimate.model.core.Limits;
import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.estimate.model.core.VenueTerms;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import lombok.Builder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

@NoArgsConstructor(access = PRIVATE)
public final class EstimateFixtures {

  public static final Pair BTC_ETH = new Pair(Asset.BTC, Asset.ETH);
  public static final Margin SOME_MARGIN = new Margin(new BigDecimal("0.005"));

  public static final VenueTerms BTC_ETH_TERMS = venueTermsBuilder().build();

  public static final Limits BTC_ETH_LIMITS = new Limits(cryptoAmount("0.00010061", Asset.BTC),
    cryptoAmount("100", Asset.BTC));

  public static final VenueQuoteResponse BTC_ETH_QUOTE = new VenueQuoteResponse(
    com.cryptoswap.venue.api.model.Asset.BTC, com.cryptoswap.venue.api.model.Asset.ETH, "20",
    new CryptoAmountResponse("0.0001", com.cryptoswap.venue.api.model.Asset.BTC),
    new CryptoAmountResponse("100", com.cryptoswap.venue.api.model.Asset.BTC), "0.001",
    new CryptoAmountResponse("0.001", com.cryptoswap.venue.api.model.Asset.ETH));

  public static final VenueQuoteResponse BTC_ETH_QUOTE_WITH_HIGH_VENUE_MINIMUM = new VenueQuoteResponse(
    com.cryptoswap.venue.api.model.Asset.BTC, com.cryptoswap.venue.api.model.Asset.ETH, "20",
    new CryptoAmountResponse("0.01", com.cryptoswap.venue.api.model.Asset.BTC),
    new CryptoAmountResponse("100", com.cryptoswap.venue.api.model.Asset.BTC), "0.001",
    new CryptoAmountResponse("0.001", com.cryptoswap.venue.api.model.Asset.ETH));

  public static final VenueQuoteResponse ETH_USDT_QUOTE = new VenueQuoteResponse(
    com.cryptoswap.venue.api.model.Asset.ETH, com.cryptoswap.venue.api.model.Asset.USDT, "3000",
    new CryptoAmountResponse("0.002", com.cryptoswap.venue.api.model.Asset.ETH),
    new CryptoAmountResponse("900", com.cryptoswap.venue.api.model.Asset.ETH), "0.001",
    new CryptoAmountResponse("1.5", com.cryptoswap.venue.api.model.Asset.USDT));

  public static final Estimate BTC_ETH_SEND_ESTIMATE = new Estimate(BTC_ETH, Side.SEND,
    cryptoAmount("0.5", Asset.BTC), cryptoAmount("9.93905", Asset.ETH), BTC_ETH_LIMITS);

  public static final Estimate BTC_ETH_RECEIVE_ESTIMATE = new Estimate(BTC_ETH, Side.RECEIVE,
    cryptoAmount("0.50306588", Asset.BTC), cryptoAmount("10", Asset.ETH), BTC_ETH_LIMITS);

  @Builder(builderMethodName = "venueTermsBuilder", builderClassName = "VenueTermsBuilder")
  private static VenueTerms venueTerms(@Nullable Pair pair, @Nullable BigDecimal price,
    @Nullable CryptoAmount venueMinimum, @Nullable CryptoAmount venueMaximum, @Nullable BigDecimal venueFeeRate,
    @Nullable CryptoAmount networkFee) {
    return new VenueTerms(pair == null ? BTC_ETH : pair, price == null ? new BigDecimal("20") : price,
      venueMinimum == null ? cryptoAmount("0.0001", Asset.BTC) : venueMinimum,
      venueMaximum == null ? cryptoAmount("100", Asset.BTC) : venueMaximum,
      venueFeeRate == null ? new BigDecimal("0.001") : venueFeeRate,
      networkFee == null ? cryptoAmount("0.001", Asset.ETH) : networkFee);
  }

  public static CryptoAmount cryptoAmount(String value, Asset asset) {
    return new CryptoAmount(new BigDecimal(value), asset);
  }
}
