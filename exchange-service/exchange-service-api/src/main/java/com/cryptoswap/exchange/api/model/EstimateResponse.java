package com.cryptoswap.exchange.api.model;

// An Estimate on a floating rate: what the Guest sends and will probably receive. The amount on the
// side the Guest entered is theirs; the other is computed. The Venue fee, the network fee and our
// Margin are built into the rate, so no fee is listed. The minimum and maximum are in the send Asset.
public record EstimateResponse(
  Asset send,
  Asset receive,
  Side side,
  CryptoAmountResponse sendAmount,
  CryptoAmountResponse receiveAmount,
  CryptoAmountResponse minimum,
  CryptoAmountResponse maximum) {
}
