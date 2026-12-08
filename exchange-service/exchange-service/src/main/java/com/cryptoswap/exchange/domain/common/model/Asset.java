package com.cryptoswap.exchange.domain.common.model;

public enum Asset {

  BTC(8, Network.BITCOIN), ETH(18, Network.ETHEREUM), USDT(6, Network.ETHEREUM), USDC(6, Network.ETHEREUM);

  private final int decimals;
  private final Network network;

  Asset(int decimals, Network network) {
    this.decimals = decimals;
    this.network = network;
  }

  public int decimals() {
    return decimals;
  }

  public Network network() {
    return network;
  }

  public boolean paysItsOwnNetworkFee() {
    return this == BTC || this == ETH;
  }
}
