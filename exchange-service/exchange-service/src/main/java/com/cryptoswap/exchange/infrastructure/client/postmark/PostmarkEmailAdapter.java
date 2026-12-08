package com.cryptoswap.exchange.infrastructure.client.postmark;

import com.cryptoswap.exchange.application.config.NotifierProperties;
import com.cryptoswap.exchange.application.config.PostmarkProperties;
import com.cryptoswap.exchange.domain.exceptions.EmailRefusedException;
import com.cryptoswap.exchange.domain.exceptions.EmailUnavailableException;
import com.cryptoswap.exchange.domain.notice.EmailSender;
import com.cryptoswap.exchange.domain.notice.model.core.Email;
import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;
import com.cryptoswap.exchange.infrastructure.client.BrokenOffAnswers;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PostmarkEmailAdapter implements EmailSender {

  static final int INACTIVE_RECIPIENT = 406;

  private static final String POSTMARK = "Postmark";

  private static final int CLIENT_ERROR = 400;
  private static final int SERVER_ERROR = 500;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int UNPROCESSABLE = 422;

  private final PostmarkClient client;
  private final PostmarkProperties postmark;
  private final NotifierProperties notifier;
  private final ObjectMapper objectMapper;

  @Override
  public EmailReceipt send(Email email) {
    var request = PostmarkEmailRequest.of(notifier.from(), email.to(), email.subject(), email.text(),
      postmark.messageStream());
    PostmarkResponse answer;
    try {
      answer = client.send(request);
    } catch (FeignException e) {
      return refusal(e);
    }
    if (answer == null || answer.errorCode() == null) {
      throw EmailUnavailableException.unusableAnswer(POSTMARK, "answered a send with no error code");
    }
    if (answer.errorCode() != 0) {
      log.error("Postmark refused a send status=200 errorCode={}", answer.errorCode());
      throw EmailRefusedException.reportedError(POSTMARK, answer.errorCode());
    }
    var messageId = answer.messageId();
    if (messageId == null || messageId.isBlank()) {
      throw EmailUnavailableException.unusableAnswer(POSTMARK, "took a send with no message ID");
    }
    return new EmailReceipt.Sent(messageId);
  }

  private EmailReceipt refusal(FeignException e) {
    var status = e.status();
    if (BrokenOffAnswers.brokenOff(e) || status < CLIENT_ERROR || status >= SERVER_ERROR
      || status == TOO_MANY_REQUESTS) {
      throw EmailUnavailableException.of(POSTMARK, status);
    }
    var errorCode = errorCode(e);
    if (status == UNPROCESSABLE && errorCode != null && errorCode == INACTIVE_RECIPIENT) {
      return new EmailReceipt.Undeliverable();
    }
    log.error("Postmark refused a send status={} errorCode={}", status, errorCode);
    throw EmailRefusedException.of(POSTMARK, status, errorCode);
  }

  private @Nullable Integer errorCode(FeignException e) {
    try {
      return objectMapper.readValue(e.contentUTF8(), PostmarkResponse.class).errorCode();
    } catch (JacksonException unreadable) {
      return null;
    }
  }
}
