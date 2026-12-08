package com.cryptoswap.custody.application.controller.webhook;

import com.cryptoswap.custody.application.config.BitGoProperties;
import com.cryptoswap.custody.domain.exceptions.InvalidWebhookException;
import com.cryptoswap.custody.domain.webhook.TransferNoticeService;
import lombok.RequiredArgsConstructor;
import java.io.IOException;
import java.io.InputStream;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class BitGoWebhookController {

  static final String SIGNATURE_HEADER = "X-Signature-SHA256";
  static final int MAX_BODY = 64 * 1024;

  private final TransferNoticeService transferNoticeService;

  @PostMapping(BitGoProperties.TRANSFER_WEBHOOK_PATH)
  public ResponseEntity<Void> transfer(HttpServletRequest request,
    @RequestHeader(name = SIGNATURE_HEADER, required = false) @Nullable String signature) throws IOException {
    transferNoticeService.receive(boundedBody(request.getInputStream()), signature);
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
