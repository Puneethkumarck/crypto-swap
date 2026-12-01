package com.cryptoswap.custody.infrastructure.client.bitgo;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

// BitGo Express. Every route it serves, its own utilities such as verifyaddress included, is
// under /api/v2 (BitGoJS modules/express/src/typedRoutes/api/v2).
@FeignClient(name = "bitgo", url = "${application.clients.bitgo.url}", configuration = BitGoFeignConfiguration.class)
public interface BitGoFeignClient {

  @PostMapping("/api/v2/{coin}/wallet/{walletId}/address")
  BitGoAddressResponse createAddress(@PathVariable("coin") String coin, @PathVariable("walletId") String walletId,
    @RequestBody BitGoCreateAddressRequest request);

  @PostMapping("/api/v2/{coin}/verifyaddress")
  BitGoVerifyAddressResponse verifyAddress(@PathVariable("coin") String coin,
    @RequestBody BitGoVerifyAddressRequest request);

  // Express passes this route through to BitGo's API.
  @GetMapping("/api/v2/{coin}/wallet/{walletId}/transfer/{transferId}")
  BitGoTransferResponse getTransfer(@PathVariable("coin") String coin, @PathVariable("walletId") String walletId,
    @PathVariable("transferId") String transferId);

  @PostMapping("/api/v2/{coin}/wallet/{walletId}/sendcoins")
  BitGoSendCoinsResponse sendCoins(@PathVariable("coin") String coin, @PathVariable("walletId") String walletId,
    @RequestBody BitGoSendCoinsRequest request);

  // Express passes this route through to BitGo's API (BitGoJS wallet.transferBySequenceId).
  @GetMapping("/api/v2/{coin}/wallet/{walletId}/transfer/sequenceId/{sequenceId}")
  BitGoTransferResponse getTransferBySequenceId(@PathVariable("coin") String coin,
    @PathVariable("walletId") String walletId, @PathVariable("sequenceId") String sequenceId);

  // Express passes this route through to BitGo's API (BitGoJS baseCoin.feeEstimate).
  @GetMapping("/api/v2/{coin}/tx/fee")
  BitGoFeeEstimateResponse getFeeEstimate(@PathVariable("coin") String coin);
}
