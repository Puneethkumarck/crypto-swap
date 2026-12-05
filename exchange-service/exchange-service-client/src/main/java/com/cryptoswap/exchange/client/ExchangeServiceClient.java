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

// exchange-service's guest routes (ADR-0012), which take no credential. A call that needs the Venue
// throws VenueUnavailableException when the Venue gives no current answer, which the caller may retry
// later (ADR-0019); every call throws ExchangeServiceException when exchange-service refuses it,
// fails, or cannot be reached.
public interface ExchangeServiceClient {

  List<AssetResponse> assets();

  List<PairResponse> pairs();

  LimitsResponse limits(Asset send, Asset receive);

  // The amount is the Guest's text, such as 0.5, on the given side of the pair.
  EstimateResponse estimate(Asset send, Asset receive, Side side, String amount);

  // Creates an Exchange, or returns the one an earlier call with the same key created. The key is a
  // random (version 4) UUID the caller makes and keeps for its retries. Throws
  // ServiceUnavailableException when a service the creation needs is unavailable; retry with the same key.
  // clientIp is the address of the Guest the caller acts for, sent as X-Client-IP, which exchange-service limits
  // creations by (ADR-0027); a caller behind the ingress passes on the address the ingress set.
  ExchangeResponse createExchange(String idempotencyKey, String clientIp, CreateExchangeRequest request);

  ExchangeResponse exchange(UUID exchangeId);

  // Gives the Refund Address an Exchange in Refund Pending waits for, with the action secret its creator holds
  // (ADR-0009), and returns the Exchange with its refund under way. The key is a random (version 4) UUID the caller
  // makes for this address and keeps for its retries: a retry with the same key and address returns the Exchange as it
  // is, and the same key with another address is refused with 422.
  ExchangeResponse giveRefundAddress(UUID exchangeId, String idempotencyKey, RefundAddressRequest request);

  // Answers the new Estimate an Exchange in Awaiting Approval waits on, with the action secret its creator holds
  // (ADR-0009), and returns the Exchange with the answer on file. The key is a random (version 4) UUID the caller makes
  // for this answer and keeps for its retries: a retry with the same key and answer returns the Exchange as it is, and
  // the same key with the other answer is refused with 422. An Exchange that waits for no answer is refused with 409.
  ExchangeResponse answerApproval(UUID exchangeId, String idempotencyKey, ApprovalRequest request);
}
