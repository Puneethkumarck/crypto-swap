package com.cryptoswap.exchange.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A Guest's creation of an Exchange of 0.5 BTC for ETH on the guest-estimate spec's worked example, and
// the answers for it.
@NoArgsConstructor(access = PRIVATE)
public final class GuestExchangeFixtures {

  public static final String SOME_IDEMPOTENCY_KEY = "8d6e4b2a-1f3c-4e5d-8b7a-9c0d1e2f3a4b";
  // The key the Guest's browser sends with the Refund Address it gives in Refund Pending (#31).
  public static final String SOME_REFUND_ADDRESS_KEY = "3f2a7c1e-5b4d-4a6e-9c8b-0d1e2f3a4b5c";
  // The X-Client-IP the ingress sets on a creation (ADR-0027).
  public static final String SOME_CLIENT_IP = "198.51.100.4";
  // 32 random bytes in base64url, as the website makes it.
  public static final String SOME_ACTION_SECRET = "q8Zr2vN5xK0bL7cW3mT9pY4dH6sF1gJ2aE8uR5oI0nM";
  // The receive side of BTC to ETH: an Ethereum address (EIP-55).
  public static final String SOME_RECIPIENT_ADDRESS = "0x52908400098527886E0F7030069857D2E4169EE7";
  // The send side: a Bitcoin address.
  public static final String SOME_REFUND_ADDRESS = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq";
  public static final String SOME_EMAIL = "guest@example.com";
  public static final String SOME_DEPOSIT_ADDRESS = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh";

  public static final CreateExchangeRequest CREATE_EXCHANGE_REQUEST = createExchangeRequestBuilder().build();
  // The Refund Address the Guest gives in Refund Pending, with the action secret the Exchange was created with (#31).
  public static final RefundAddressRequest REFUND_ADDRESS_REQUEST = refundAddressRequestBuilder().build();
  // The key the website makes for one answer to a new Estimate (#32).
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

  // The answer for CREATE_EXCHANGE_REQUEST: 0.5 BTC to send for an Estimate of 9.93905 ETH, in Waiting.
  public static ExchangeResponse exchangeResponse(UUID exchangeId, Instant depositDeadline) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.WAITING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline, null, false, null);
  }

  // The same Exchange in Expired: no deposit arrived by its deadline.
  public static ExchangeResponse expiredExchangeResponse(UUID exchangeId, Instant depositDeadline) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.EXPIRED, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline, null, false, null);
  }

  // The same Exchange in Confirming, with its 0.5 BTC deposit at this many of its 2 confirmations.
  public static ExchangeResponse confirmingExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, int confirmations) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.CONFIRMING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), confirmations, 2), false,
      null);
  }

  // The same Exchange with its 0.5 BTC deposit confirmed, while it waits for an operator because a step failed: its
  // Posting was refused, or its Posting result or screening decision did not arrive in time.
  public static ExchangeResponse delayedExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.CONFIRMING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), true, null);
  }

  // The same Exchange in Exchanging once its clear 0.5 BTC deposit is swept to the Venue; delayed while it waits for
  // an operator because the sweep failed, or its result, the Venue's credit or the sweep's Posting did not come.
  public static ExchangeResponse exchangingExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, boolean delayed) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.EXCHANGING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), delayed, null);
  }

  // The same Exchange held in Verifying because screening held its confirmed 0.5 BTC deposit.
  public static ExchangeResponse verifyingExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.VERIFYING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), false,
      VerifyingReason.DEPOSIT_SCREENING);
  }

  // The same Exchange in Sending once its proceeds are converted and their payout requested; delayed while it waits
  // for an operator because the payout failed or its result did not come in time. No payout shows until it completed.
  public static ExchangeResponse sendingExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, boolean delayed) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.SENDING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), delayed, null, null);
  }

  // The same Exchange in Finished, with the payout the Venue confirmed: its hash and the ETH the Guest received.
  public static ExchangeResponse finishedExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, String payoutHash, String received) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.FINISHED, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), false, null,
      new PayoutResponse(payoutHash, new CryptoAmountResponse(received, Asset.ETH)));
  }

  // The same Exchange once its confirmed 0.5 BTC deposit was found outside the pair's limits and a refund is due
  // (#30): Refund Pending while no Refund Address is on file (#31), Failed while the refund is in flight or cannot be
  // made, Refunded once confirmed. delayed while it waits for an operator.
  public static ExchangeResponse refundExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, ExchangeStatus status, RefundResponse refund, boolean delayed) {
    return new ExchangeResponse(exchangeId, status, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), delayed, null, null,
      FailedReason.AMOUNT_OUTSIDE_LIMITS, refund);
  }

  // The same Exchange in Awaiting Approval once the fresh Estimate for its 0.5 BTC drifted to 9.7 ETH (#32), with the
  // deadline for the Guest's answer and the answer once given.
  public static ExchangeResponse awaitingApprovalExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, Instant approvalDeadline, @Nullable ApprovalAnswer answer) {
    return awaitingApprovalExchangeResponse(exchangeId, depositDeadline, transactionHash, "9.7", approvalDeadline,
      answer);
  }

  // As above, with this fresh receive amount in ETH.
  public static ExchangeResponse awaitingApprovalExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, String freshReceive, Instant approvalDeadline, @Nullable ApprovalAnswer answer) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.AWAITING_APPROVAL, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), false, null, null,
      null, null, new ApprovalResponse(new CryptoAmountResponse("0.5", Asset.BTC),
        new CryptoAmountResponse(freshReceive, Asset.ETH), approvalDeadline, answer));
  }

  // The same Exchange refunded because the Guest declined the new Estimate or did not answer it in time (#32): Refund
  // Pending while the refund is in flight.
  public static ExchangeResponse unapprovedRefundExchangeResponse(UUID exchangeId, Instant depositDeadline,
    String transactionHash, FailedReason reason, RefundResponse refund) {
    return new ExchangeResponse(exchangeId, ExchangeStatus.REFUND_PENDING, Asset.BTC, Asset.ETH, Side.SEND,
      new CryptoAmountResponse("0.5", Asset.BTC), new CryptoAmountResponse("9.93905", Asset.ETH),
      SOME_DEPOSIT_ADDRESS, depositDeadline,
      new DepositResponse(transactionHash, new CryptoAmountResponse("0.5", Asset.BTC), 2, 2), false, null, null,
      reason, refund);
  }

  // A BTC refund of this amount: requested, or confirmed with this hash.
  public static RefundResponse refundResponse(RefundState state, String sent, @Nullable String hash) {
    return new RefundResponse(state, new CryptoAmountResponse(sent, Asset.BTC), hash);
  }

  // A refund that sent nothing: the deposit is too small to return, or no Refund Address is on file.
  public static RefundResponse refundResponse(RefundState state) {
    return new RefundResponse(state, null, null);
  }
}
