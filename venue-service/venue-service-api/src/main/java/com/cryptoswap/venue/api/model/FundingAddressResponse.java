package com.cryptoswap.venue.api.model;

// Where on the Venue to send an Asset: the Venue's deposit address on the Asset's own network.
public record FundingAddressResponse(Asset asset, String address) {
}
