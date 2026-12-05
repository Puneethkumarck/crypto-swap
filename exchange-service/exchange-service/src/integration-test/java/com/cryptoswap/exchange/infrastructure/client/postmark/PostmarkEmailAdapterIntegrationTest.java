package com.cryptoswap.exchange.infrastructure.client.postmark;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EMAIL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exceptions.EmailRefusedException;
import com.cryptoswap.exchange.domain.exceptions.EmailUnavailableException;
import com.cryptoswap.exchange.domain.notice.EmailSender;
import com.cryptoswap.exchange.domain.notice.model.core.Email;
import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.stubs.postmark.PostmarkAnswer;
import com.cryptoswap.exchange.test.stubs.postmark.PostmarkEmail;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

// Postmark's answers classed as ADR-0019 classes a vendor's (ADR-0028, #41). Postmark has no idempotency key, so a
// send is never resent: each test sees one call.
class PostmarkEmailAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String SOME_MESSAGE_ID = "b7bc2f4a-e38e-4336-af7d-e6c392c2f817";
  private static final Email SOME_NOTICE = new Email(SOME_EMAIL, "Your Exchange is finished",
    "Your Exchange is finished.\n");
  private static final PostmarkEmail SOME_POSTMARK_EMAIL = PostmarkEmail.of(SOME_EMAIL, "Your Exchange is finished",
    "Your Exchange is finished.\n");

  private final EmailSender sender;

  @Autowired
  PostmarkEmailAdapterIntegrationTest(ObjectMapper objectMapper, EmailSender sender) {
    super(objectMapper);
    this.sender = sender;
  }

  @Test
  void shouldSendOnePlainTextEmailWithTrackingOffAndAnswerItsMessageId() {
    // given
    postmark.stubSend(SOME_POSTMARK_EMAIL, SOME_MESSAGE_ID);

    // when
    var actual = sender.send(SOME_NOTICE);

    // then
    assertThat(actual).isEqualTo(new EmailReceipt.Sent(SOME_MESSAGE_ID));
    assertThat(postmark.sends(SOME_POSTMARK_EMAIL)).isEqualTo(1);
  }

  @Test
  void shouldAnswerUndeliverableForAnInactiveRecipient() {
    // given
    postmark.stubSendError(SOME_POSTMARK_EMAIL, 422, PostmarkAnswer.refused(406,
      "You tried to send to recipient(s) that have been marked as inactive."));

    // when
    var actual = sender.send(SOME_NOTICE);

    // then
    assertThat(actual).isEqualTo(new EmailReceipt.Undeliverable());
  }

  @ParameterizedTest
  @ValueSource(ints = {500, 503, 429})
  void shouldBeUnavailableOnAServerErrorOrATooManyRequestsAndSendOnce(int status) {
    // given
    postmark.stubSendError(SOME_POSTMARK_EMAIL, status, PostmarkAnswer.refused(100, "Maintenance"));

    // when / then
    assertThatThrownBy(() -> sender.send(SOME_NOTICE))
      .isInstanceOf(EmailUnavailableException.class)
      .hasMessage("Postmark is unavailable, status " + status);
    assertThat(postmark.sends(SOME_POSTMARK_EMAIL)).isEqualTo(1);
  }

  @Test
  void shouldBeUnavailableWhenTheConnectionBreaks() {
    // given
    postmark.stubSendFault(SOME_POSTMARK_EMAIL);

    // when / then
    assertThatThrownBy(() -> sender.send(SOME_NOTICE))
      .isInstanceOf(EmailUnavailableException.class)
      .hasMessage("Postmark is unavailable, status 0");
    assertThat(postmark.sends(SOME_POSTMARK_EMAIL)).isEqualTo(1);
  }

  @Test
  void shouldBeRefusedWhenPostmarkRefusesTheServerToken() {
    // given
    postmark.stubSendError(SOME_POSTMARK_EMAIL, 401, PostmarkAnswer.refused(10, "Bad or missing API token"));

    // when / then
    assertThatThrownBy(() -> sender.send(SOME_NOTICE))
      .isInstanceOf(EmailRefusedException.class)
      .hasMessage("Postmark refused a send with status 401 and error code 10");
  }

  @Test
  void shouldBeRefusedOnAnotherUnprocessableEmail() {
    // given
    postmark.stubSendError(SOME_POSTMARK_EMAIL, 422, PostmarkAnswer.refused(400,
      "The 'From' address you supplied is not a Sender Signature on your account."));

    // when / then
    assertThatThrownBy(() -> sender.send(SOME_NOTICE))
      .isInstanceOf(EmailRefusedException.class)
      .hasMessage("Postmark refused a send with status 422 and error code 400");
  }

  // Postmark gives 300 for an invalid address and for a malformed request of ours alike, so it does not name the
  // recipient as the fault: a refusal of ours, never a notice silently recorded as undeliverable.
  @Test
  void shouldBeRefusedOnAnInvalidEmailRequest() {
    // given
    postmark.stubSendError(SOME_POSTMARK_EMAIL, 422, PostmarkAnswer.refused(300, "Invalid email request"));

    // when / then
    assertThatThrownBy(() -> sender.send(SOME_NOTICE))
      .isInstanceOf(EmailRefusedException.class)
      .hasMessage("Postmark refused a send with status 422 and error code 300");
  }

  @Test
  void shouldBeRefusedWhenAnOkAnswerReportsAnError() {
    // given
    postmark.stubSendBody(SOME_POSTMARK_EMAIL, 200, "{\"ErrorCode\":300,\"Message\":\"Invalid email request\"}");

    // when / then
    assertThatThrownBy(() -> sender.send(SOME_NOTICE))
      .isInstanceOf(EmailRefusedException.class)
      .hasMessage("Postmark refused a send with error code 300");
  }

  @Test
  void shouldBeUnavailableWhenAnOkAnswerHasNoMessageId() {
    // given
    postmark.stubSendBody(SOME_POSTMARK_EMAIL, 200, "{\"ErrorCode\":0,\"Message\":\"OK\"}");

    // when / then
    assertThatThrownBy(() -> sender.send(SOME_NOTICE))
      .isInstanceOf(EmailUnavailableException.class)
      .hasMessage("Postmark took a send with no message ID");
  }

  @Test
  void shouldBeUnavailableWhenAnOkAnswerIsNotJson() {
    // given
    postmark.stubSendBody(SOME_POSTMARK_EMAIL, 200, "not json");

    // when / then
    assertThatThrownBy(() -> sender.send(SOME_NOTICE)).isInstanceOf(EmailUnavailableException.class);
  }
}
