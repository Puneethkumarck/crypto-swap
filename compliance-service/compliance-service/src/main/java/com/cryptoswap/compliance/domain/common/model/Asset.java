package com.cryptoswap.compliance.domain.common.model;

public enum Asset {

  BTC("BTC", "Bitcoin", 8), ETH("ETH", "Ethereum", 18), USDT("USDT", "Ethereum", 6), USDC("USDC", "Ethereum", 6);

  private final String coin;
  private final String network;
  private final int decimals;

  Asset(String coin, String network, int decimals) {
    this.coin = coin;
    this.network = network;
    this.decimals = decimals;
  }

  public String coin() {
    return coin;
  }

  public String network() {
    return network;
  }

  public int decimals() {
    return decimals;
  }
}
