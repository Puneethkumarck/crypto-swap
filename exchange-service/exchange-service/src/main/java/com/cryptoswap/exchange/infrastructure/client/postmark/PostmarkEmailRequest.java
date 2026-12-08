package com.cryptoswap.exchange.infrastructure.client.postmark;

import com.fasterxml.jackson.annotation.JsonProperty;

record PostmarkEmailRequest(
  @JsonProperty("From") String from,
  @JsonProperty("To") String to,
  @JsonProperty("Subject") String subject,
  @JsonProperty("TextBody") String textBody,
  @JsonProperty("MessageStream") String messageStream,
  @JsonProperty("TrackOpens") boolean trackOpens,
  @JsonProperty("TrackLinks") String trackLinks) {

  static final String NO_LINK_TRACKING = "None";

  static PostmarkEmailRequest of(String from, String to, String subject, String textBody, String messageStream) {
    return new PostmarkEmailRequest(from, to, subject, textBody, messageStream, false, NO_LINK_TRACKING);
  }

  @Override
  public String toString() {
    return "PostmarkEmailRequest[subject=%s, messageStream=%s]".formatted(subject, messageStream);
  }
}
