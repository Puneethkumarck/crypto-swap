package com.cryptoswap.custody.application.controller.webhook;

import com.cryptoswap.custody.domain.deposit.DepositNotificationService;
import com.cryptoswap.custody.domain.exceptions.InvalidWebhookException;
import lombok.RequiredArgsConstructor;
import java.io.IOException;
import java.io.InputStream;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// The custody vendor's public webhook route (ADR-0012). It is admitted without a credential, so
// it reads at most MAX_BODY bytes from a caller it does not know yet; the body is kept as raw
// bytes so its signature is checked over exactly what arrived. 200 tells BitGo the notification
// is handled (or ignored); any other answer makes it deliver again.
@RestController
@RequestMapping("/webhooks/bitgo")
@RequiredArgsConstructor
public class BitGoWebhookController {

  static final String SIGNATURE_HEADER = "X-Signature-SHA256";
  // A BitGo notification is well under 1 KiB.
  static final int MAX_BODY = 64 * 1024;

  private final DepositNotificationService depositNotificationService;

  @PostMapping("/transfers")
  public ResponseEntity<Void> transfer(HttpServletRequest request,
    @RequestHeader(name = SIGNATURE_HEADER, required = false) @Nullable String signature) throws IOException {
    depositNotificationService.receive(boundedBody(request.getInputStream()), signature);
    return ResponseEntity.ok().build();
  }

  private static byte[] boundedBody(InputStream input) throws IOException {
    var body = input.readNBytes(MAX_BODY + 1);
    if (body.length > MAX_BODY) {
      throw InvalidWebhookException.tooLarge(MAX_BODY);
    }
    return body;
  }
}
