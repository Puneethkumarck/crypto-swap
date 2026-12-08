package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.ApprovalRequest;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.api.model.RefundAddressRequest;
import com.cryptoswap.exchange.api.model.Side;
import java.util.List;
import java.util.UUID;

public interface ExchangeServiceClient {

  List<AssetResponse> assets();

  List<PairResponse> pairs();

  LimitsResponse limits(Asset send, Asset receive);

  EstimateResponse estimate(Asset send, Asset receive, Side side, String amount);

  ExchangeResponse createExchange(String idempotencyKey, String clientIp, CreateExchangeRequest request);

  ExchangeResponse exchange(UUID exchangeId);

  ExchangeResponse giveRefundAddress(UUID exchangeId, String idempotencyKey, RefundAddressRequest request);

  ExchangeResponse answerApproval(UUID exchangeId, String idempotencyKey, ApprovalRequest request);
}
