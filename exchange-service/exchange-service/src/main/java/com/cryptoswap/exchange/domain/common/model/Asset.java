package com.cryptoswap.exchange.domain.common.model;

// The coins a Guest can exchange, each on its network (ADR-0013). USDT and USDC are their ERC-20
// tokens on Ethereum.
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
}
