package com.cryptoswap.compliance.infrastructure.client.didit;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

// Didit's wallet screening API. DiditScreeningAdapter is its only caller. The API key header and the
// timeouts are set under spring.cloud.openfeign.client.config.didit.
@FeignClient(name = "didit", url = "${application.clients.didit.url}")
interface DiditFeignClient {

  @PostMapping(value = "/v3/wallet-screening/", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  DiditWalletScreeningResponse screenWallet(@RequestBody DiditWalletScreeningRequest request);

  @PostMapping(value = "/v3/transactions/", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  DiditTransactionResponse createTransaction(@RequestBody DiditTransactionRequest request);
}
