package com.cryptoswap.custody.domain.common.model;

public enum Network {

  BITCOIN("Bitcoin"), ETHEREUM("Ethereum");

  private final String displayName;

  Network(String displayName) {
    this.displayName = displayName;
  }

  public String displayName() {
    return displayName;
  }
}
