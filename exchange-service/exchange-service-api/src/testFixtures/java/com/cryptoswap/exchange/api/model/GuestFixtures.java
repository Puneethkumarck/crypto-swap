package com.cryptoswap.exchange.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.util.List;

// The guest routes' answers for the guest-estimate spec's worked example: BTC to ETH at 20 ETH per
// BTC, a Venue fee rate of 0.001, a network fee of 0.001 ETH, Venue limits of 0.0001 to 100 BTC and a
// Margin of 0.005.
@NoArgsConstructor(access = PRIVATE)
public final class GuestFixtures {

  public static final List<AssetResponse> ASSETS_RESPONSE = List.of(new AssetResponse(Asset.BTC, Network.BITCOIN, 8),
    new AssetResponse(Asset.ETH, Network.ETHEREUM, 18), new AssetResponse(Asset.USDT, Network.ETHEREUM, 6),
    new AssetResponse(Asset.USDC, Network.ETHEREUM, 6));

  public static final LimitsResponse BTC_ETH_LIMITS_RESPONSE = new LimitsResponse(Asset.BTC, Asset.ETH,
    amount("0.00010061", Asset.BTC), amount("100", Asset.BTC));

  // 0.5 BTC sent: 0.5 x 19.8801 - 0.001 ETH.
  public static final EstimateResponse BTC_ETH_SEND_ESTIMATE_RESPONSE = new EstimateResponse(Asset.BTC, Asset.ETH,
    Side.SEND, amount("0.5", Asset.BTC), amount("9.93905", Asset.ETH), amount("0.00010061", Asset.BTC),
    amount("100", Asset.BTC));

  // 10 ETH to receive: (10 + 0.001) / 19.8801 BTC, rounded up.
  public static final EstimateResponse BTC_ETH_RECEIVE_ESTIMATE_RESPONSE = new EstimateResponse(Asset.BTC,
    Asset.ETH, Side.RECEIVE, amount("0.50306588", Asset.BTC), amount("10", Asset.ETH),
    amount("0.00010061", Asset.BTC), amount("100", Asset.BTC));

  public static CryptoAmountResponse amount(String value, Asset asset) {
    return new CryptoAmountResponse(value, asset);
  }
}
