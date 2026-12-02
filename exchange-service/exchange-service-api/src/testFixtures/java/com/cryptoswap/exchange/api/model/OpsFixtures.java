package com.cryptoswap.exchange.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// An operator's requests to the Ops Console routes.
@NoArgsConstructor(access = PRIVATE)
public final class OpsFixtures {

  public static final String SOME_PAUSE_REASON = "Venue outage";
  public static final String SOME_RESUME_REASON = "Venue back";

  public static final CreationPauseRequest PAUSE_BTC_ETH = pauseRequestBuilder().build();
  public static final CreationPauseRequest PAUSE_ALL = pauseRequestBuilder().send(null).receive(null).build();

  public static CreationPauseRequest.CreationPauseRequestBuilder pauseRequestBuilder() {
    return CreationPauseRequest.builder().send(Asset.BTC).receive(Asset.ETH).reason(SOME_PAUSE_REASON);
  }

  public static CreationPauseRequest.CreationPauseRequestBuilder resumeRequestBuilder() {
    return pauseRequestBuilder().reason(SOME_RESUME_REASON);
  }
}
