package com.cryptoswap.venue.api.model;

public record VenueQuoteResponse(
  Asset send,
  Asset receive,
  String price,
  CryptoAmountResponse minimum,
  CryptoAmountResponse maximum,
  String venueFeeRate,
  CryptoAmountResponse networkFee) {
}
