package com.cryptoswap.exchange.infrastructure.client.postmark;

import com.fasterxml.jackson.annotation.JsonProperty;

// Postmark's POST /email body (ADR-0028): one plain text message on a message stream. Open tracking is off and link
// tracking is None, so the link, which can carry an action token, is never rewritten through Postmark's click
// tracker (#41).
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

  // The recipient and the text, which can carry an action token, are never printed.
  @Override
  public String toString() {
    return "PostmarkEmailRequest[subject=%s, messageStream=%s]".formatted(subject, messageStream);
  }
}
