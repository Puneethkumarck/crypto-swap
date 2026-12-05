package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_SEND_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createExchangeBuilder;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.api.model.ComplianceRecordFixtures;
import com.cryptoswap.compliance.api.model.ReviewFixtures;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStage;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.OpsComplianceRecordResponse;
import com.cryptoswap.exchange.api.model.OpsDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeSummaryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingEntryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingResponse;
import com.cryptoswap.exchange.api.model.Side;
import com.cryptoswap.exchange.api.model.StageHistoryResponse;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummary;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ScreeningResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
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

// What the Ops Console reads of an Exchange (#36): the search's summaries, and the Postings and compliance record
// as exchange-service holds them once read from ledger-service and compliance-service. The values are those of
// ledger-service-api's and compliance-service-api's fixtures.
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

  // The fixtures' Exchange as the search lists it while Waiting.
  public static final ExchangeSummary SOME_EXCHANGE_SUMMARY = summaryOf(createdExchange());

  // The Exchange as the search lists it: the view's columns, never its action secret hash.
  public static ExchangeSummary summaryOf(Exchange exchange) {
    var deposit = exchange.deposit();
    return new ExchangeSummary(exchange.publicId(), exchange.getCurrentState(), exchange.sendAmount(),
      exchange.receiveAmount(), exchange.depositAddress(), exchange.recipientAddress(), exchange.refundAddress(),
      deposit == null ? null : deposit.transactionHash(), exchange.createdAt());
  }

  // The Exchange as a row of exchange_search_view.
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
      .createdAt(exchange.createdAt())
      .build();
  }

  // A transaction hash of 64 hexadecimal characters that only this Exchange's deposit has, so a search by hash finds
  // it alone among Exchanges that share a database.
  public static String transactionHashOf(UUID exchangeId) {
    var hex = exchangeId.toString().replace("-", "");
    return hex + hex;
  }

  // The Exchange as the search answers it.
  public static OpsExchangeSummaryResponse summaryResponseOf(Exchange exchange) {
    var deposit = exchange.deposit();
    return new OpsExchangeSummaryResponse(exchange.publicId(), ExchangeStatus.valueOf(exchange.status().name()),
      ExchangeStage.valueOf(exchange.getCurrentState().name()), amountOf(exchange.sendAmount()),
      amountOf(exchange.receiveAmount()), exchange.depositAddress(), exchange.recipientAddress(),
      exchange.refundAddress(), deposit == null ? null : deposit.transactionHash(), exchange.createdAt());
  }

  // An Exchange a Guest created, as the search lists it once in the Status and Stage given; when it was created is the
  // service's own clock, so a business test ignores it.
  public static OpsExchangeSummaryResponse summaryResponseOf(ExchangeResponse created, ExchangeStatus status,
    ExchangeStage stage, String recipientAddress, @Nullable String refundAddress, @Nullable String transactionHash) {
    return new OpsExchangeSummaryResponse(created.exchangeId(), status, stage, created.sendAmount(),
      created.receiveAmount(), created.depositAddress(), recipientAddress, refundAddress, transactionHash,
      Instant.EPOCH);
  }

  // A Stage the service moved the Exchange to by itself; when is the service's own clock, so a business test ignores
  // it.
  public static StageHistoryResponse systemStageHistory(ExchangeStage stage) {
    return new StageHistoryResponse(stage, Instant.EPOCH, "system", null);
  }

  // The Exchange as an operator views it.
  public static OpsExchangeResponse exchangeResponseOf(Exchange exchange) {
    var deposit = exchange.deposit();
    return new OpsExchangeResponse(exchange.publicId(), ExchangeStatus.valueOf(exchange.status().name()),
      ExchangeStage.valueOf(exchange.getCurrentState().name()), Side.valueOf(exchange.side().name()),
      amountOf(exchange.sendAmount()), amountOf(exchange.receiveAmount()), exchange.depositAddress(),
      exchange.recipientAddress(), exchange.refundAddress(), exchange.depositDeadline(), exchange.createdAt(),
      exchange.isDelayed(),
      deposit == null
        ? null
        : new OpsDepositResponse(deposit.transferId(), deposit.transactionHash(),
          amountOf(deposit.amount()), deposit.confirmations(), deposit.requiredConfirmations()),
      exchange.stageHistory().stream().map(entry -> new StageHistoryResponse(
        ExchangeStage.valueOf(entry.stage().name()), entry.changedAt().toInstant(), entry.changedBy().name(),
        entry.reason())).toList());
  }

  // A Posting as the Ops Console answers it.
  public static OpsPostingResponse postingResponseOf(Posting posting) {
    return new OpsPostingResponse(posting.postingId(), posting.reference(), posting.description(), posting.postedAt(),
      posting.entries().stream().map(entry -> new OpsPostingEntryResponse(
        com.cryptoswap.exchange.api.model.LedgerAccount.valueOf(entry.account().name()),
        com.cryptoswap.exchange.api.model.EntrySide.valueOf(entry.side().name()), amountOf(entry.amount()))).toList());
  }

  // fullComplianceRecord as the Ops Console answers it.
  public static OpsComplianceRecordResponse fullComplianceRecordResponse(UUID exchangeId) {
    var record = fullComplianceRecord(exchangeId);
    return new OpsComplianceRecordResponse(exchangeId,
      record.recipientAddressScreenings().stream()
        .map(screening -> new OpsComplianceRecordResponse.RecipientAddressScreening(
          com.cryptoswap.exchange.api.model.Asset.valueOf(screening.asset().name()),
          screening.address(), com.cryptoswap.exchange.api.model.ScreeningResult.valueOf(screening.result().name()),
          com.cryptoswap.exchange.api.model.ScreeningDecision.valueOf(screening.decision().name()),
          screening.screenedAt()))
        .toList(),
      record.depositScreenings().stream().map(screening -> new OpsComplianceRecordResponse.DepositScreening(
        screening.reference(), screening.depositAddress(), screening.transactionHash(), amountOf(screening.amount()),
        com.cryptoswap.exchange.api.model.ScreeningResult.valueOf(screening.result().name()),
        com.cryptoswap.exchange.api.model.ScreeningDecision.valueOf(screening.decision().name()),
        screening.screenedAt())).toList(),
      record.reviewDecisions().stream().map(decision -> new OpsComplianceRecordResponse.ReviewDecision(
        decision.idempotencyKey(), com.cryptoswap.exchange.api.model.ReviewOutcome.valueOf(decision.outcome().name()),
        decision.operator(), decision.decidedAt())).toList(),
      record.kycDocuments().stream().map(document -> new OpsComplianceRecordResponse.KycDocument(
        document.idempotencyKey(), document.documentReference(), document.operator(), document.linkedAt())).toList());
  }

  public static CryptoAmountResponse amountOf(CryptoAmount amount) {
    return new CryptoAmountResponse(amount.toPlainString(),
      com.cryptoswap.exchange.api.model.Asset.valueOf(amount.asset().name()));
  }

  // CREATE_EXCHANGE in Waiting under a new Exchange ID and key, created at the time given with these addresses, so
  // a search can tell Exchanges apart.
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

  // The deposit's Posting, as ledger-service-api's PostingFixtures.postingResponse records it.
  public static Posting depositPosting(UUID postingId, String reference, Instant postedAt) {
    return new Posting(postingId, reference, "Deposit received", postedAt, List.of(
      new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, cryptoAmount("0.5", Asset.BTC)),
      new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.CREDIT, cryptoAmount("0.5", Asset.BTC))));
  }

  // Two Postings of the fixtures' Exchange on the first page.
  public static final PostingPage SOME_POSTING_PAGE = new PostingPage(List.of(
    depositPosting(SOME_POSTING_ID, SOME_POSTING_REFERENCE, SOME_POSTED_AT),
    depositPosting(OTHER_POSTING_ID, OTHER_POSTING_REFERENCE, OTHER_POSTED_AT)), 0, 20, 2);

  // compliance-service-api's ComplianceRecordFixtures.fullComplianceRecord, as exchange-service holds it.
  public static ComplianceRecord fullComplianceRecord(UUID exchangeId) {
    return new ComplianceRecord(exchangeId,
      List.of(new ComplianceRecord.RecipientAddressScreening(Asset.ETH, ComplianceRecordFixtures.SOME_SCREENED_ADDRESS,
        ScreeningResult.CLEAR, ScreeningDecision.PROCEED, ComplianceRecordFixtures.SOME_SCREENED_AT)),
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
