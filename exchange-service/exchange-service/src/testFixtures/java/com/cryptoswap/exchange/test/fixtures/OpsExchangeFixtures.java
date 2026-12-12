package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_SEND_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createExchangeBuilder;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FAILURE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_BINANCE_ORDER_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_ORDER_FAILURE;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.api.model.ComplianceRecordFixtures;
import com.cryptoswap.compliance.api.model.ReviewFixtures;
import com.cryptoswap.exchange.api.model.ComplianceReviewOutcome;
import com.cryptoswap.exchange.api.model.CooldownReviewActionKind;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStage;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExtraDepositKind;
import com.cryptoswap.exchange.api.model.ExtraDepositStatus;
import com.cryptoswap.exchange.api.model.OpsComplianceRecordResponse;
import com.cryptoswap.exchange.api.model.OpsCooldownReviewActionResponse;
import com.cryptoswap.exchange.api.model.OpsDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeSummaryResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositHoldingTransferResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositOrderKind;
import com.cryptoswap.exchange.api.model.OpsExtraDepositOrderResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositReturnResponse;
import com.cryptoswap.exchange.api.model.OpsPostingEntryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingResponse;
import com.cryptoswap.exchange.api.model.OpsTransferKind;
import com.cryptoswap.exchange.api.model.OpsTransferResponse;
import com.cryptoswap.exchange.api.model.OpsTransferState;
import com.cryptoswap.exchange.api.model.OpsVenueOrderResponse;
import com.cryptoswap.exchange.api.model.Side;
import com.cryptoswap.exchange.api.model.StageHistoryResponse;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummary;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ScreeningResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExchangeTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositHoldingTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferKind;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrder;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.Posting;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingPage;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import com.cryptoswap.exchange.domain.exchange.model.query.ListPostingsQuery;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExchangeSearchViewEntity;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@NoArgsConstructor(access = PRIVATE)
public final class OpsExchangeFixtures {

  public static final UUID SOME_POSTING_ID = UUID.fromString("3c9e7a12-6b4d-4f8a-a1e5-9d2b7c4f0e68");
  public static final UUID OTHER_POSTING_ID = UUID.fromString("7d1f3b5a-9c2e-4a6b-8d0f-1e3c5a7b9d20");
  public static final Instant SOME_POSTED_AT = Instant.parse("2026-12-02T11:15:40.000001Z");
  public static final Instant OTHER_POSTED_AT = Instant.parse("2026-12-02T11:20:40.000002Z");
  public static final String SOME_POSTING_REFERENCE = SOME_EXCHANGE_ID + ":DEPOSIT_POSTING_TRIGGERED";
  public static final String OTHER_POSTING_REFERENCE = SOME_EXCHANGE_ID + ":OTHER";

  public static final ListExchangesQuery LIST_ALL_EXCHANGES = new ListExchangesQuery(null, null, null, null, 0,
    ListExchangesQuery.DEFAULT_SIZE);
  public static final ListPostingsQuery SOME_POSTINGS_QUERY = new ListPostingsQuery(SOME_EXCHANGE_ID, 0,
    ListPostingsQuery.DEFAULT_SIZE);

  public static final OpsVenueOrderResponse FIRST_ORDER_IN_FLIGHT_RESPONSE = new OpsVenueOrderResponse(1,
    FIRST_ORDER_REFERENCE, btcResponse("0.5"), com.cryptoswap.exchange.api.model.Asset.ETH, OpsTransferState.REQUESTED,
    null, null, null, null, null,
    null, null);
  public static final OpsVenueOrderResponse FIRST_ORDER_FILLED_RESPONSE = new OpsVenueOrderResponse(1,
    FIRST_ORDER_REFERENCE, btcResponse("0.5"), com.cryptoswap.exchange.api.model.Asset.ETH,
    OpsTransferState.COMPLETED, SOME_BINANCE_ORDER_ID, btcResponse("0.5"), btcResponse("0"), btcResponse("0"),
    ethResponse("8.1234"), ethResponse("0.0081234"), null);
  public static final OpsVenueOrderResponse FIRST_ORDER_PART_FILLED_RESPONSE = new OpsVenueOrderResponse(1,
    FIRST_ORDER_REFERENCE, btcResponse("0.5"), com.cryptoswap.exchange.api.model.Asset.ETH, OpsTransferState.COMPLETED,
    SOME_BINANCE_ORDER_ID,
    btcResponse("0.3"), btcResponse("0.2"), btcResponse("0.19"), ethResponse("4.8"), ethResponse("0.0048"), null);
  public static final OpsVenueOrderResponse SECOND_ORDER_FILLED_RESPONSE = new OpsVenueOrderResponse(2,
    SECOND_ORDER_REFERENCE, btcResponse("0.19"), com.cryptoswap.exchange.api.model.Asset.ETH,
    OpsTransferState.COMPLETED, SOME_BINANCE_ORDER_ID,
    btcResponse("0.19"), btcResponse("0"), btcResponse("0"), ethResponse("3.04"), ethResponse("0.00304"), null);
  public static final OpsVenueOrderResponse FIRST_ORDER_FAILED_RESPONSE = new OpsVenueOrderResponse(1,
    FIRST_ORDER_REFERENCE, btcResponse("0.5"), com.cryptoswap.exchange.api.model.Asset.ETH, OpsTransferState.FAILED,
    null, null, null, null, null,
    null, SOME_ORDER_FAILURE);

  public static final OpsTransferResponse SWEEP_IN_FLIGHT_RESPONSE = new OpsTransferResponse(OpsTransferKind.SWEEP,
    SOME_SWEEP_REFERENCE, btcResponse("0.5"), null, SOME_FUNDING_ADDRESS, OpsTransferState.REQUESTED, null, null, null,
    null, null);
  public static final OpsTransferResponse COMPLETED_SWEEP_RESPONSE = new OpsTransferResponse(OpsTransferKind.SWEEP,
    SOME_SWEEP_REFERENCE, btcResponse("0.5"), null, SOME_FUNDING_ADDRESS, OpsTransferState.COMPLETED, SOME_SWEEP_HASH,
    btcResponse("0.0001"), null, null, null);
  public static final OpsTransferResponse COMPLETED_PAYOUT_RESPONSE = new OpsTransferResponse(OpsTransferKind.PAYOUT,
    SOME_PAYOUT_REFERENCE, ethResponse("8.07470021"), null, SOME_RECIPIENT_ADDRESS, OpsTransferState.COMPLETED,
    SOME_PAYOUT_HASH, ethResponse("0.0004"), SOME_BINANCE_WITHDRAWAL_ID, ethResponse("8.07430021"), null);
  public static final OpsTransferResponse TWO_ORDERS_PAYOUT_RESPONSE = new OpsTransferResponse(
    OpsTransferKind.PAYOUT, SOME_PAYOUT_REFERENCE, ethResponse("7.7929992"), null, SOME_RECIPIENT_ADDRESS,
    OpsTransferState.COMPLETED, SOME_PAYOUT_HASH, ethResponse("0.0004"), SOME_BINANCE_WITHDRAWAL_ID,
    ethResponse("7.7925992"), null);
  public static final OpsTransferResponse FAILED_PAYOUT_RESPONSE = new OpsTransferResponse(OpsTransferKind.PAYOUT,
    SOME_PAYOUT_REFERENCE, ethResponse("8.07470021"), null, SOME_RECIPIENT_ADDRESS, OpsTransferState.FAILED, null,
    null, null, null, SOME_PAYOUT_FAILURE);
  public static final OpsTransferResponse COMPLETED_REFUND_RESPONSE = new OpsTransferResponse(OpsTransferKind.REFUND,
    SOME_REFUND_REFERENCE, btcResponse("0.4999"), btcResponse("0.0001"), SOME_REFUND_ADDRESS,
    OpsTransferState.COMPLETED, SOME_REFUND_HASH, btcResponse("0.00009"), null, null, null);
  public static final OpsTransferResponse COMPLETED_HOLDING_MOVE_RESPONSE = new OpsTransferResponse(
    OpsTransferKind.HOLDING_MOVE, SOME_HOLDING_MOVE_REFERENCE, btcResponse("0.4999"), btcResponse("0.0001"), null,
    OpsTransferState.COMPLETED, SOME_HOLDING_MOVE_HASH, btcResponse("0.00009"), null, null, null);
  public static final OpsTransferResponse HOLDING_REFUND_IN_FLIGHT_RESPONSE = new OpsTransferResponse(
    OpsTransferKind.REFUND_FROM_HOLDING, SOME_HOLDING_REFUND_REFERENCE, btcResponse("0.4998"), btcResponse("0.0001"),
    SOME_REFUND_ADDRESS, OpsTransferState.REQUESTED, null, null, null, null, null);

  public static String sweepHashOf(UUID exchangeId) {
    return new StringBuilder(transactionHashOf(exchangeId)).reverse().toString();
  }

  private static CryptoAmountResponse btcResponse(String value) {
    return new CryptoAmountResponse(value, com.cryptoswap.exchange.api.model.Asset.BTC);
  }

  private static CryptoAmountResponse ethResponse(String value) {
    return new CryptoAmountResponse(value, com.cryptoswap.exchange.api.model.Asset.ETH);
  }

  public static final ExchangeSummary SOME_EXCHANGE_SUMMARY = summaryOf(createdExchange());

  public static ExchangeSummary summaryOf(Exchange exchange) {
    var deposit = exchange.deposit();
    return new ExchangeSummary(exchange.publicId(), exchange.getCurrentState(), exchange.openExtraDeposits(),
      exchange.refundPendingExtraDeposits(), exchange.sendAmount(),
      exchange.receiveAmount(), exchange.depositAddress(), exchange.recipientAddress(), exchange.refundAddress(),
      deposit == null ? null : deposit.transactionHash(), exchange.createdAt());
  }

  public static ExchangeSearchViewEntity searchViewRowOf(Exchange exchange) {
    var deposit = exchange.deposit();
    return ExchangeSearchViewEntity.builder()
      .id(exchange.publicId())
      .publicId(exchange.publicId())
      .stage(exchange.getCurrentState())
      .sendAsset(exchange.sendAmount().asset())
      .receiveAsset(exchange.receiveAmount().asset())
      .sendAmount(exchange.sendAmount().value())
      .receiveAmount(exchange.receiveAmount().value())
      .depositAddress(exchange.depositAddress())
      .recipientAddress(exchange.recipientAddress())
      .refundAddress(exchange.refundAddress())
      .depositTransactionHash(deposit == null ? null : deposit.transactionHash())
      .sweepTransactionHash(hashOf(exchange, TransferKind.SWEEP))
      .payoutTransactionHash(hashOf(exchange, TransferKind.PAYOUT))
      .refundTransactionHash(exchange.refund() == null
        ? null
        : hashOf(exchange, exchange.holdingMove() == null
          ? TransferKind.REFUND
          : TransferKind.REFUND_FROM_HOLDING))
      .holdingMoveTransactionHash(hashOf(exchange, TransferKind.HOLDING_MOVE))
      .createdAt(exchange.createdAt())
      .build();
  }

  private static @Nullable String hashOf(Exchange exchange, TransferKind kind) {
    return exchange.transfers().stream().filter(transfer -> transfer.kind() == kind).findFirst()
      .map(ExchangeTransfer::transactionHash).orElse(null);
  }

  public static String transactionHashOf(UUID exchangeId) {
    var hex = exchangeId.toString().replace("-", "");
    return hex + hex;
  }

  public static OpsExchangeSummaryResponse summaryResponseOf(Exchange exchange) {
    var deposit = exchange.deposit();
    return new OpsExchangeSummaryResponse(exchange.publicId(), ExchangeStatus.valueOf(exchange.status().name()),
      ExchangeStage.valueOf(exchange.getCurrentState().name()), amountOf(exchange.sendAmount()),
      amountOf(exchange.receiveAmount()), exchange.depositAddress(), exchange.recipientAddress(),
      exchange.refundAddress(), deposit == null ? null : deposit.transactionHash(), exchange.createdAt());
  }

  public static OpsExchangeSummaryResponse summaryResponseOf(ExchangeResponse created, ExchangeStatus status,
    ExchangeStage stage, String recipientAddress, @Nullable String refundAddress, @Nullable String transactionHash) {
    return new OpsExchangeSummaryResponse(created.exchangeId(), status, stage, created.sendAmount(),
      created.receiveAmount(), created.depositAddress(), recipientAddress, refundAddress, transactionHash,
      Instant.EPOCH);
  }

  public static StageHistoryResponse systemStageHistory(ExchangeStage stage) {
    return new StageHistoryResponse(stage, Instant.EPOCH, "system", null);
  }

  public static OpsExchangeResponse exchangeResponseOf(Exchange exchange) {
    return exchangeResponseOf(exchange,
      exchange.venueOrders().stream().map(OpsExchangeFixtures::venueOrderResponseOf).toList(),
      exchange.transfers().stream().map(OpsExchangeFixtures::transferResponseOf).toList());
  }

  public static OpsExchangeResponse exchangeResponseOf(Exchange exchange, List<OpsVenueOrderResponse> venueOrders,
    List<OpsTransferResponse> transfers) {
    var deposit = exchange.deposit();
    return new OpsExchangeResponse(exchange.publicId(), ExchangeStatus.valueOf(exchange.status().name()),
      ExchangeStage.valueOf(exchange.getCurrentState().name()), Side.valueOf(exchange.side().name()),
      amountOf(exchange.sendAmount()), amountOf(exchange.receiveAmount()), exchange.depositAddress(),
      exchange.recipientAddress(), exchange.refundAddress(), exchange.heldRefundAddress(), exchange.depositDeadline(),
      exchange.createdAt(),
      exchange.isDelayed(),
      deposit == null
        ? null
        : new OpsDepositResponse(deposit.transferId(), deposit.transactionHash(),
          amountOf(deposit.amount()), deposit.confirmations(), deposit.requiredConfirmations()),
      venueOrders, transfers, exchange.stageHistory().stream().map(entry -> new StageHistoryResponse(
        ExchangeStage.valueOf(entry.stage().name()), entry.changedAt().toInstant(), entry.changedBy().name(),
        entry.reason())).toList(),
      ExchangeStatus.valueOf(exchange.ownStatus().name()),
      exchange.extraDeposits().stream().map(OpsExchangeFixtures::extraDepositResponseOf).toList());
  }

  public static OpsExtraDepositResponse extraDepositResponseOf(ExtraDeposit deposit) {
    var sent = deposit.depositReturn();
    return new OpsExtraDepositResponse(deposit.publicId(), ExtraDepositKind.valueOf(deposit.kind().name()),
      deposit.transferId(), deposit.transactionHash(),
      amountOf(deposit.amount()), deposit.confirmations(), deposit.requiredConfirmations(),
      ExtraDepositStatus.valueOf(deposit.getCurrentState().name()), deposit.countsAsOpen(), deposit.underReview(),
      deposit.belowMinimum(),
      deposit.delayed(),
      deposit.isReturnable(), deposit.offersRetry(), deposit.firstSeenAt(), deposit.droppedAt(),
      sent == null
        ? null
        : new OpsExtraDepositReturnResponse(sent.attempt(), sent.destinationAddress(), amountOf(sent.amount()),
          amountOf(sent.withheld()), OpsTransferState.valueOf(sent.state().name()), sent.transactionHash(),
          sent.networkFee() == null ? null : amountOf(sent.networkFee())),
      deposit.pendingOrder()
        .map(order -> new OpsExtraDepositOrderResponse(OpsExtraDepositOrderKind.valueOf(order.kind().name()),
          order.destinationAddress(), order.reason(), order.operator(),
          order.feeEstimate() == null ? null : amountOf(order.feeEstimate()), order.orderedAt()))
        .orElse(null),
      deposit.reviewActions().stream()
        .map(action -> new OpsCooldownReviewActionResponse(CooldownReviewActionKind.valueOf(action.kind().name()),
          action.reason(), action.operator(), action.screeningReference(), action.rescreened(),
          action.reportMadeAt(), action.at()))
        .toList(),
      deposit.reportDue(), deposit.reportMadeAt().orElse(null), deposit.refundPending(),
      deposit.awaitingAddressSince(), holdingResponseOf(deposit, deposit.holdingMove(), ExtraDeposit.Step.HOLD),
      holdingResponseOf(deposit, deposit.holdingRefund(), ExtraDeposit.Step.CLAIM), deposit.wasClosed());
  }

  private static @Nullable OpsExtraDepositHoldingTransferResponse holdingResponseOf(ExtraDeposit deposit,
    @Nullable ExtraDepositHoldingTransfer transfer, ExtraDeposit.Step step) {
    if (transfer == null) {
      return null;
    }
    var fee = transfer.networkFee();
    return new OpsExtraDepositHoldingTransferResponse(transfer.attempt(),
      deposit.referenceOf(step, transfer.attempt()), transfer.destinationAddress(), amountOf(transfer.amount()),
      amountOf(transfer.withheld()), OpsTransferState.valueOf(transfer.state().name()), transfer.transactionHash(),
      fee == null ? null : amountOf(fee));
  }

  public static OpsPostingResponse postingResponseOf(Posting posting) {
    return new OpsPostingResponse(posting.postingId(), posting.reference(), posting.description(), posting.postedAt(),
      posting.entries().stream().map(entry -> new OpsPostingEntryResponse(
        com.cryptoswap.exchange.api.model.LedgerAccount.valueOf(entry.account().name()),
        com.cryptoswap.exchange.api.model.EntrySide.valueOf(entry.side().name()), amountOf(entry.amount()))).toList());
  }

  public static OpsComplianceRecordResponse fullComplianceRecordResponse(UUID exchangeId) {
    var record = fullComplianceRecord(exchangeId);
    return new OpsComplianceRecordResponse(exchangeId,
      record.recipientAddressScreenings().stream()
        .map(screening -> new OpsComplianceRecordResponse.RecipientAddressScreening(
          com.cryptoswap.exchange.api.model.Asset.valueOf(screening.asset().name()),
          screening.address(), com.cryptoswap.exchange.api.model.ScreeningResult.valueOf(screening.result().name()),
          com.cryptoswap.exchange.api.model.ScreeningDecision.valueOf(screening.decision().name()),
          screening.screenedAt(), screening.reference()))
        .toList(),
      record.depositScreenings().stream().map(screening -> new OpsComplianceRecordResponse.DepositScreening(
        screening.reference(), screening.depositAddress(), screening.transactionHash(), amountOf(screening.amount()),
        com.cryptoswap.exchange.api.model.ScreeningResult.valueOf(screening.result().name()),
        com.cryptoswap.exchange.api.model.ScreeningDecision.valueOf(screening.decision().name()),
        screening.screenedAt())).toList(),
      record.reviewDecisions().stream().map(decision -> new OpsComplianceRecordResponse.ReviewDecision(
        decision.idempotencyKey(), ComplianceReviewOutcome.valueOf(decision.outcome().name()),
        decision.operator(), decision.decidedAt(), decision.depositReference())).toList(),
      record.kycDocuments().stream().map(document -> new OpsComplianceRecordResponse.KycDocument(
        document.idempotencyKey(), document.documentReference(), document.operator(), document.linkedAt())).toList());
  }

  public static OpsVenueOrderResponse venueOrderResponseOf(VenueOrder order) {
    return new OpsVenueOrderResponse(order.number(), order.reference(), amountOf(order.amount()),
      com.cryptoswap.exchange.api.model.Asset.valueOf(order.receiveAsset().name()),
      OpsTransferState.valueOf(order.state().name()), order.venueOrderReference(), amountOrNull(order.sold()),
      amountOrNull(order.unfilled()), amountOrNull(order.tradableRemainder()), amountOrNull(order.proceeds()),
      amountOrNull(order.venueFee()), order.failureReason());
  }

  public static OpsTransferResponse transferResponseOf(ExchangeTransfer transfer) {
    return new OpsTransferResponse(OpsTransferKind.valueOf(transfer.kind().name()), transfer.reference(),
      amountOf(transfer.amount()), amountOrNull(transfer.withheld()), transfer.destinationAddress(),
      OpsTransferState.valueOf(transfer.state().name()), transfer.transactionHash(),
      amountOrNull(transfer.networkFee()), transfer.venueWithdrawalReference(), amountOrNull(transfer.amountReceived()),
      transfer.failureReason());
  }

  public static @Nullable CryptoAmountResponse amountOrNull(@Nullable CryptoAmount amount) {
    return amount == null ? null : amountOf(amount);
  }

  public static CryptoAmountResponse amountOf(CryptoAmount amount) {
    return new CryptoAmountResponse(amount.toPlainString(),
      com.cryptoswap.exchange.api.model.Asset.valueOf(amount.asset().name()));
  }

  public static Exchange exchangeCreatedAt(Instant createdAt, String depositAddress, String recipientAddress,
    String refundAddress) {
    var request = createExchangeBuilder()
      .idempotencyKey(new IdempotencyKey(UUID.randomUUID()))
      .recipientAddress(recipientAddress)
      .refundAddress(refundAddress)
      .build();
    return Exchange.createNew(new NewExchange(Exchange.newExchangeId(), request, BTC_ETH_SEND_ESTIMATE,
      depositAddress, SOME_IP_KEY), SOME_DEPOSIT_WINDOW, Clock.fixed(createdAt, ZoneOffset.UTC)).exchange();
  }

  public static Posting depositPosting(UUID postingId, String reference, Instant postedAt) {
    return new Posting(postingId, reference, "Deposit received", postedAt, List.of(
      new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, cryptoAmount("0.5", Asset.BTC)),
      new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.CREDIT, cryptoAmount("0.5", Asset.BTC))));
  }

  public static final PostingPage SOME_POSTING_PAGE = new PostingPage(List.of(
    depositPosting(SOME_POSTING_ID, SOME_POSTING_REFERENCE, SOME_POSTED_AT),
    depositPosting(OTHER_POSTING_ID, OTHER_POSTING_REFERENCE, OTHER_POSTED_AT)), 0, 20, 2);

  public static ComplianceRecord fullComplianceRecord(UUID exchangeId) {
    return new ComplianceRecord(exchangeId,
      List.of(new ComplianceRecord.RecipientAddressScreening(Asset.ETH, ComplianceRecordFixtures.SOME_SCREENED_ADDRESS,
        ScreeningResult.CLEAR, ScreeningDecision.PROCEED, ComplianceRecordFixtures.SOME_SCREENED_AT,
        exchangeId + ":RECIPIENT_ADDRESS")),
      List.of(new ComplianceRecord.DepositScreening(exchangeId + ":DEPOSIT_SCREENING_TRIGGERED",
        ComplianceRecordFixtures.SOME_DEPOSIT_ADDRESS, ComplianceRecordFixtures.SOME_TRANSACTION_HASH,
        cryptoAmount("0.5", Asset.BTC), ScreeningResult.FLAGGED, ScreeningDecision.HOLD,
        ComplianceRecordFixtures.SOME_DEPOSIT_SCREENED_AT)),
      List.of(new ComplianceRecord.ReviewDecision(ReviewFixtures.SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE,
        ReviewFixtures.SOME_OPERATOR, ComplianceRecordFixtures.SOME_DECIDED_AT)),
      List.of(new ComplianceRecord.KycDocument(ComplianceRecordFixtures.SOME_KYC_IDEMPOTENCY_KEY,
        ReviewFixtures.SOME_DOCUMENT_REFERENCE,
        ReviewFixtures.SOME_OPERATOR, ComplianceRecordFixtures.SOME_LINKED_AT)));
  }
}
