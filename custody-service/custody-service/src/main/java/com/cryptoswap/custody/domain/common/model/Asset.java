package com.cryptoswap.custody.domain.common.model;

public enum Asset {

  BTC(Network.BITCOIN, 8), ETH(Network.ETHEREUM, 18), USDT_ERC20(Network.ETHEREUM, 6), USDC_ERC20(Network.ETHEREUM, 6);

  private final Network network;
  private final int decimals;

  Asset(Network network, int decimals) {
    this.network = network;
    this.decimals = decimals;
  }

  public Network network() {
    return network;
  }

  public int decimals() {
    return decimals;
  }

  public Asset feeAsset() {
    return switch (network) {
      case BITCOIN -> BTC;
      case ETHEREUM -> ETH;
    };
  }
}
