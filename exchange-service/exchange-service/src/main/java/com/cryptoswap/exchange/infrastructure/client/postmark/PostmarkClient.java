package com.cryptoswap.exchange.infrastructure.client.postmark;

import org.jspecify.annotations.Nullable;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

// Postmark's email API (ADR-0028): POST /email sends one message. PostmarkFeignConfiguration adds the server token.
@FeignClient(name = "postmark", url = "${application.clients.postmark.url}",
  configuration = PostmarkFeignConfiguration.class)
interface PostmarkClient {

  @PostMapping("/email")
  @Nullable
  PostmarkResponse send(@RequestBody PostmarkEmailRequest request);
}
