package com.cryptoswap.custody.application.controller.webhook;

import com.cryptoswap.custody.domain.deposit.DepositNotificationService;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// The custody vendor's public webhook route (ADR-0012). It is admitted without a credential; the
// body is taken as raw bytes so its signature is checked over exactly what arrived. 200 tells
// BitGo the notification is handled (or ignored); any other answer makes it deliver again.
@RestController
@RequestMapping("/webhooks/bitgo")
@RequiredArgsConstructor
public class BitGoWebhookController {

  static final String SIGNATURE_HEADER = "X-Signature-SHA256";
  private static final byte[] NO_BODY = new byte[0];

  private final DepositNotificationService depositNotificationService;

  @PostMapping("/transfers")
  public ResponseEntity<Void> transfer(@RequestBody(required = false) byte @Nullable [] body,
    @RequestHeader(name = SIGNATURE_HEADER, required = false) @Nullable String signature) {
    depositNotificationService.receive(body == null ? NO_BODY : body, signature);
    return ResponseEntity.ok().build();
  }
}
