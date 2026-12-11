package com.cryptoswap.exchange.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@NoArgsConstructor(access = PRIVATE)
public final class GuestExchangeFixtures {

  public static final String SOME_IDEMPOTENCY_KEY = "8d6e4b2a-1f3c-4e5d-8b7a-9c0d1e2f3a4b";
  public static final String SOME_REFUND_ADDRESS_KEY = "3f2a7c1e-5b4d-4a6e-9c8b-0d1e2f3a4b5c";
  public static final String SOME_CLIENT_IP = "198.51.100.4";
  public static final String SOME_ACTION_SECRET = "q8Zr2vN5xK0bL7cW3mT9pY4dH6sF1gJ2aE8uR5oI0nM";
  public static final String SOME_RECIPIENT_ADDRESS = "0x52908400098527886E0F7030069857D2E4169EE7";
  public static final String SOME_REFUND_ADDRESS = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq";
  public static final String SOME_EMAIL = "guest@example.com";
  public static final String SOME_DEPOSIT_ADDRESS = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh";

  public static final CreateExchangeRequest CREATE_EXCHANGE_REQUEST = createExchangeRequestBuilder().build();
  public static final CreateExchangeRequest CREATE_EXCHANGE_REQUEST_WITHOUT_REFUND_ADDRESS = createExchangeRequestBuilder()
    .refundAddress(null).build();
  public static final RefundAddressRequest REFUND_ADDRESS_REQUEST = refundAddressRequestBuilder().build();
  public static final String SOME_APPROVAL_KEY = "3f7b1c9e-2d4a-4e8b-9c6f-1a2b3c4d5e6f";
  public static final ApprovalRequest APPROVAL_REQUEST = approvalRequestBuilder().build();

  public static ApprovalRequest.ApprovalRequestBuilder approvalRequestBuilder() {
    return ApprovalRequest.builder().answer(ApprovalDecision.APPROVE).actionSecret(SOME_ACTION_SECRET);
  }

  public static RefundAddressRequest.RefundAddressRequestBuilder refundAddressRequestBuilder() {
    return RefundAddressRequest.builder().refundAddress(SOME_REFUND_ADDRESS).actionSecret(SOME_ACTION_SECRET);
  }

  public static CreateExchangeRequest.CreateExchangeRequestBuilder createExchangeRequestBuilder() {
    return CreateExchangeRequest.builder()
      .send(Asset.BTC)
      .receive(Asset.ETH)
      .side(Side.SEND)
      .amount("0.5")
      .recipientAddress(SOME_RECIPIENT_ADDRESS)
      .refundAddress(SOME_REFUND_ADDRESS)
      .email(SOME_EMAIL)
      .actionSecret(SOME_ACTION_SECRET);
  }

  public static ExchangeResponse exchangeResponse(UUID exchangeId, Instant depositDeadline) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.WAITING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline, null, false, null);
  }

  public static ExchangeResponse expiredExchangeResponse(UUID exchangeId, Instant depositDeadline) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.EXPIRED, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline, null, false, null);
  }

  public static ExchangeResponse confirmingExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, int confirmations) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.CONFIRMING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), confirmations, 2), false,
      null);
  }

  public static ExchangeResponse delayedExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.CONFIRMING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), true, null);
  }

  public static ExchangeResponse exchangingExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, boolean delayed) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.EXCHANGING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), delayed, null);
  }

  public static ExchangeResponse verifyingExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.VERIFYING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), false,
      VerifyingReason.DEPOSIT_SCREENING);
  }

  public static ExchangeResponse sendingExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, boolean delayed) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.SENDING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), delayed, null, null);
  }

  public static ExchangeResponse finishedExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, String payoutHash, String received) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.FINISHED, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), false, null,
      new PayoutResponse(payoutHash, new CryptoAmountResponse(received, Asset.ETH)));
  }

  public static ExchangeResponse refundExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, ExchangeStatus status, RefundResponse refund, boolean delayed) {
    return new ExchangeResponse(exchangeId, status, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), delayed, null, null,
      FailedReason.AMOUNT_OUTSIDE_LIMITS, refund);
  }

  public static ExchangeResponse awaitingApprovalExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, Instant approvalDeadline, @Nullable ApprovalAnswer answer) {
    return awaitingApprovalExchangeResponse(exchangeId, depositDeadline, transactionHash, "9.7", approvalDeadline,
      answer);
  }

  public static ExchangeResponse awaitingApprovalExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, String freshReceive, Instant approvalDeadline, @Nullable ApprovalAnswer answer) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.AWAITING_APPROVAL, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), false, null, null,
      null, null, new ApprovalResponse(new CryptoAmountResponse("0.5", Asset.BTC),
        new CryptoAmountResponse(freshReceive, Asset.ETH), approvalDeadline, answer));
  }

  public static ExchangeResponse unapprovedRefundExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, FailedReason reason, RefundResponse refund) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.REFUND_PENDING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), false, null, null,
      reason, refund);
  }

  public static RefundResponse refundResponse(RefundState state, String sent, @Nullable String hash) {
    return new RefundResponse(state, new CryptoAmountResponse(sent, Asset.BTC), hash);
  }

  public static RefundResponse refundResponse(RefundState state) {
    return new RefundResponse(state, null, null);
  }
}
