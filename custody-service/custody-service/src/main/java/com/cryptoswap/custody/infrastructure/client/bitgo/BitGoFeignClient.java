package com.cryptoswap.custody.infrastructure.client.bitgo;

import org.jspecify.annotations.Nullable;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "bitgo", url = "${application.clients.bitgo.url}", configuration = BitGoFeignConfiguration.class)
public interface BitGoFeignClient {

  @PostMapping("/api/v2/{coin}/wallet/{walletId}/address")
  BitGoAddressResponse createAddress(@PathVariable("coin") String coin, @PathVariable("walletId") String walletId,
    @RequestBody BitGoCreateAddressRequest request);

  @PostMapping("/api/v2/{coin}/verifyaddress")
  BitGoVerifyAddressResponse verifyAddress(@PathVariable("coin") String coin,
    @RequestBody BitGoVerifyAddressRequest request);

  @GetMapping("/api/v2/{coin}/wallet/{walletId}/transfer/{transferId}")
  BitGoTransferResponse getTransfer(@PathVariable("coin") String coin, @PathVariable("walletId") String walletId,
    @PathVariable("transferId") String transferId);

  @PostMapping("/api/v2/{coin}/wallet/{walletId}/sendcoins")
  BitGoSendCoinsResponse sendCoins(@PathVariable("coin") String coin, @PathVariable("walletId") String walletId,
    @RequestBody BitGoSendCoinsRequest request);

  @GetMapping("/api/v2/{coin}/wallet/{walletId}/transfer/sequenceId/{sequenceId}")
  BitGoTransferResponse getTransferBySequenceId(@PathVariable("coin") String coin,
    @PathVariable("walletId") String walletId, @PathVariable("sequenceId") String sequenceId);

  @GetMapping("/api/v2/{coin}/tx/fee")
  BitGoFeeEstimateResponse getFeeEstimate(@PathVariable("coin") String coin);

  @GetMapping("/api/v2/{coin}/wallet/{walletId}/webhooks")
  BitGoWebhooksResponse listWebhooks(@PathVariable("coin") String coin, @PathVariable("walletId") String walletId,
    @RequestParam(name = "allTokens", required = false) @Nullable Boolean allTokens);

  @PostMapping("/api/v2/{coin}/wallet/{walletId}/webhooks")
  void addWebhook(@PathVariable("coin") String coin, @PathVariable("walletId") String walletId,
    @RequestBody BitGoAddWebhookRequest request);

  @DeleteMapping("/api/v2/{coin}/wallet/{walletId}/webhooks")
  void removeWebhook(@PathVariable("coin") String coin, @PathVariable("walletId") String walletId,
    @RequestBody BitGoRemoveWebhookRequest request);
}
