package com.cryptoswap.venue.api.model;

// The Venue's current terms for a pair. The price is the receive amount per one unit of the send
// Asset and the Venue fee rate a fraction of the traded amount, both as decimal strings. The
// minimum and maximum are in the send Asset; the network fee is the cost of withdrawing the
// receive Asset.
public record VenueQuoteResponse(
  Asset send,
  Asset receive,
  String price,
  CryptoAmountResponse minimum,
  CryptoAmountResponse maximum,
  String venueFeeRate,
  CryptoAmountResponse networkFee) {
}
