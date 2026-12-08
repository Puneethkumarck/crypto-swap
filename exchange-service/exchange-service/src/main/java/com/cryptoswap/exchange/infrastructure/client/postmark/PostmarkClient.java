package com.cryptoswap.exchange.infrastructure.client.postmark;

import org.jspecify.annotations.Nullable;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "postmark", url = "${application.clients.postmark.url}", configuration = PostmarkFeignConfiguration.class)
interface PostmarkClient {

  @PostMapping("/email")
  @Nullable
  PostmarkResponse send(@RequestBody PostmarkEmailRequest request);
}
