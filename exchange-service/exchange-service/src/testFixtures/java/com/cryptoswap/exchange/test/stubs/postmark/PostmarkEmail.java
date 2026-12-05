package com.cryptoswap.exchange.test.stubs.postmark;

import com.fasterxml.jackson.annotation.JsonProperty;

// One email as Postmark's POST /email takes it (ADR-0028), with the test profiles' message stream, open tracking off
// and link tracking None.
public record PostmarkEmail(
  @JsonProperty("From") String from,
  @JsonProperty("To") String to,
  @JsonProperty("Subject") String subject,
  @JsonProperty("TextBody") String textBody,
  @JsonProperty("MessageStream") String messageStream,
  @JsonProperty("TrackOpens") boolean trackOpens,
  @JsonProperty("TrackLinks") String trackLinks) {

  public static final String TEST_FROM = "notices@crypto-swap.test";
  public static final String TEST_MESSAGE_STREAM = "outbound";

  public static PostmarkEmail of(String to, String subject, String textBody) {
    return new PostmarkEmail(TEST_FROM, to, subject, textBody, TEST_MESSAGE_STREAM, false, "None");
  }
}
