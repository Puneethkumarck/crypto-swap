package com.cryptoswap.exchange.application.controller.ops.mapper;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_TIME;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_MOVED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_EXCHANGE_SUMMARY;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTED_AT;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_ID;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.depositPosting;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.exchangeResponseOf;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.fullComplianceRecord;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAID_OUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FEE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.twoOrdersPaidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_OPERATOR_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_ACTION_LINK_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_KEY;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_REASON;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.sentReissue;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_KEY;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_REASON;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewOrder;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_ORDER_FAILURE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.ComplianceRecordFixtures;
import com.cryptoswap.compliance.api.model.ReviewFixtures;
import com.cryptoswap.exchange.api.model.ActionLinkOutcome;
import com.cryptoswap.exchange.api.model.ActionLinkReissueResponse;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.EntrySide;
import com.cryptoswap.exchange.api.model.ExchangeStage;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.KycDocumentLinkRequest;
import com.cryptoswap.exchange.api.model.KycDocumentLinkResponse;
import com.cryptoswap.exchange.api.model.LedgerAccount;
import com.cryptoswap.exchange.api.model.OpsComplianceRecordResponse;
import com.cryptoswap.exchange.api.model.OpsDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeSummaryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingEntryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingResponse;
import com.cryptoswap.exchange.api.model.OpsTransferKind;
import com.cryptoswap.exchange.api.model.OpsTransferResponse;
import com.cryptoswap.exchange.api.model.OpsTransferState;
import com.cryptoswap.exchange.api.model.OpsVenueOrderResponse;
import com.cryptoswap.exchange.api.model.ReissueActionLinkRequest;
import com.cryptoswap.exchange.api.model.ReviewDecisionRequest;
import com.cryptoswap.exchange.api.model.ReviewOutcome;
import com.cryptoswap.exchange.api.model.ScreeningDecision;
import com.cryptoswap.exchange.api.model.ScreeningResult;
import com.cryptoswap.exchange.api.model.SetRefundAddressRequest;
import com.cryptoswap.exchange.api.model.Side;
import com.cryptoswap.exchange.api.model.StageHistoryResponse;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentLink;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentOrder;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;

class OpsExchangeMapperTest {

  private static final CryptoAmountResponse HALF_A_BITCOIN = new CryptoAmountResponse("0.5", Asset.BTC);

  private final OpsExchangeMapper mapper = Mappers.getMapper(OpsExchangeMapper.class);

  @Test
  void shouldMapTheSearchToTheDomainsQuery() {
    // when
    var actual = mapper.toQuery(SOME_EXCHANGE_ID, ExchangeStatus.CONFIRMING, SOME_DEPOSIT_ADDRESS,
      SOME_TRANSACTION_HASH, 2, 50);

    // then
    assertThat(actual).isEqualTo(new ListExchangesQuery(SOME_EXCHANGE_ID, Exchange.Status.CONFIRMING,
      SOME_DEPOSIT_ADDRESS, SOME_TRANSACTION_HASH, 2, 50));
  }

  @Test
  void shouldMapASearchWithNoStatus() {
    // when
    var actual = mapper.toQuery(null, null, null, null, 0, 20);

    // then
    assertThat(actual).isEqualTo(new ListExchangesQuery(null, null, null, null, 0, 20));
  }

  @ParameterizedTest
  @EnumSource(Exchange.Stage.class)
  void shouldNameEveryStage(Exchange.Stage stage) {
    // when
    var actual = mapper.toResponse(stage);

    // then
    assertThat(actual.name()).isEqualTo(stage.name());
  }

  @Test
  void shouldMapASummaryWithItsStatusAndStage() {
    // given
    var receive = createdExchange().receiveAmount();

    // when
    var actual = mapper.toResponse(SOME_EXCHANGE_SUMMARY);

    // then
    assertThat(actual).isEqualTo(new OpsExchangeSummaryResponse(SOME_EXCHANGE_ID, ExchangeStatus.WAITING,
      ExchangeStage.AWAITING_DEPOSIT, HALF_A_BITCOIN, new CryptoAmountResponse(receive.toPlainString(), Asset.ETH),
      SOME_DEPOSIT_ADDRESS, SOME_RECIPIENT_ADDRESS, SOME_REFUND_ADDRESS, null, SOME_CREATION_TIME));
  }

  @Test
  void shouldMapAnExchangeWithItsDepositAndStageHistory() {
    // given
    var exchange = confirmedExchange();

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(new OpsExchangeResponse(SOME_EXCHANGE_ID, ExchangeStatus.CONFIRMING,
      ExchangeStage.DEPOSIT_CONFIRMED, Side.SEND, HALF_A_BITCOIN,
      new CryptoAmountResponse(exchange.receiveAmount().toPlainString(), Asset.ETH), SOME_DEPOSIT_ADDRESS,
      SOME_RECIPIENT_ADDRESS, SOME_REFUND_ADDRESS, SOME_DEPOSIT_DEADLINE, SOME_CREATION_TIME, false,
      new OpsDepositResponse(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, HALF_A_BITCOIN, 2, 2), List.of(), List.of(),
      List.of(new StageHistoryResponse(ExchangeStage.AWAITING_DEPOSIT, SOME_CREATION_TIME, "system", null),
        new StageHistoryResponse(ExchangeStage.DEPOSIT_CONFIRMING, SOME_DEPOSIT_TIME, "system", null),
        new StageHistoryResponse(ExchangeStage.DEPOSIT_CONFIRMED, SOME_DEPOSIT_TIME, "system", null))));
  }

  @Test
  void shouldMapAnExchangeWithNoDeposit() {
    // when
    var actual = mapper.toResponse(createdExchange());

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchangeResponseOf(createdExchange()));
  }

  @Test
  void shouldMapTheVenueOrdersAndTransfersOfAPaidOutExchange() {
    // given
    var exchange = twoOrdersPaidOutExchange();

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(exchangeResponseOf(exchange));
  }

  @Test
  void shouldMapAFailedVenueOrderWithItsReason() {
    // given
    var exchange = firstOrderSettledExchange(FAILED_ORDER);

    // when
    var actual = mapper.toResponse(exchange).venueOrders();

    // then
    assertThat(actual).containsExactly(new OpsVenueOrderResponse(1, FIRST_ORDER_REFERENCE, HALF_A_BITCOIN, Asset.ETH,
      OpsTransferState.FAILED, null, null, null, null, null, null, SOME_ORDER_FAILURE));
  }

  @Test
  void shouldMapEveryFieldOfACompletedPayout() {
    // given
    var exchange = paidOutExchange();

    // when
    var actual = mapper.toResponse(exchange).transfers().getLast();

    // then
    assertThat(actual).isEqualTo(new OpsTransferResponse(OpsTransferKind.PAYOUT, SOME_PAYOUT_REFERENCE,
      new CryptoAmountResponse(SOME_PAYOUT_AMOUNT.toPlainString(), Asset.ETH), null, SOME_RECIPIENT_ADDRESS,
      OpsTransferState.COMPLETED, SOME_PAYOUT_HASH, new CryptoAmountResponse(SOME_PAYOUT_FEE.toPlainString(),
        Asset.ETH),
      SOME_BINANCE_WITHDRAWAL_ID, new CryptoAmountResponse(SOME_PAID_OUT.toPlainString(), Asset.ETH),
      null));
  }

  @Test
  void shouldMapTheMoveToTheHoldingWalletAndTheRefundFromIt() {
    // given
    var exchange = holdingRefundingExchange();

    // when
    var actual = mapper.toResponse(exchange).transfers();

    // then
    assertThat(actual).containsExactly(
      new OpsTransferResponse(OpsTransferKind.HOLDING_MOVE, SOME_HOLDING_MOVE_REFERENCE,
        new CryptoAmountResponse(SOME_MOVED_AMOUNT.toPlainString(), Asset.BTC),
        new CryptoAmountResponse(SOME_REFUND_FEE_ESTIMATE.toPlainString(), Asset.BTC), null,
        OpsTransferState.COMPLETED, SOME_HOLDING_MOVE_HASH,
        new CryptoAmountResponse(SOME_HOLDING_MOVE_NETWORK_FEE.toPlainString(), Asset.BTC), null, null, null),
      new OpsTransferResponse(OpsTransferKind.REFUND_FROM_HOLDING, SOME_HOLDING_REFUND_REFERENCE,
        new CryptoAmountResponse(SOME_HOLDING_REFUNDED_AMOUNT.toPlainString(), Asset.BTC),
        new CryptoAmountResponse(SOME_REFUND_FEE_ESTIMATE.toPlainString(), Asset.BTC), SOME_REFUND_ADDRESS,
        OpsTransferState.REQUESTED, null, null, null, null, null));
  }

  @Test
  void shouldMapNoVenueOrderOrTransferOfAWaitingExchange() {
    // when
    var actual = mapper.toResponse(createdExchange());

    // then
    assertThat(List.of(actual.venueOrders(), actual.transfers())).containsExactly(List.of(), List.of());
  }

  @Test
  void shouldMapAPostingWithItsEntries() {
    // when
    var actual = mapper.toResponse(depositPosting(SOME_POSTING_ID, SOME_POSTING_REFERENCE, SOME_POSTED_AT));

    // then
    assertThat(actual).isEqualTo(new OpsPostingResponse(SOME_POSTING_ID, SOME_POSTING_REFERENCE, "Deposit received",
      SOME_POSTED_AT, List.of(
        new OpsPostingEntryResponse(LedgerAccount.CUSTODY, EntrySide.DEBIT, HALF_A_BITCOIN),
        new OpsPostingEntryResponse(LedgerAccount.OWED_TO_GUESTS, EntrySide.CREDIT, HALF_A_BITCOIN))));
  }

  @Test
  void shouldMapAComplianceRecordWithEveryList() {
    // when
    var actual = mapper.toResponse(fullComplianceRecord(SOME_EXCHANGE_ID));

    // then
    assertThat(actual).isEqualTo(new OpsComplianceRecordResponse(SOME_EXCHANGE_ID,
      List.of(new OpsComplianceRecordResponse.RecipientAddressScreening(Asset.ETH,
        ComplianceRecordFixtures.SOME_SCREENED_ADDRESS, ScreeningResult.CLEAR, ScreeningDecision.PROCEED,
        ComplianceRecordFixtures.SOME_SCREENED_AT)),
      List.of(new OpsComplianceRecordResponse.DepositScreening(SOME_EXCHANGE_ID + ":DEPOSIT_SCREENING_TRIGGERED",
        ComplianceRecordFixtures.SOME_DEPOSIT_ADDRESS, ComplianceRecordFixtures.SOME_TRANSACTION_HASH,
        HALF_A_BITCOIN, ScreeningResult.FLAGGED, ScreeningDecision.HOLD,
        ComplianceRecordFixtures.SOME_DEPOSIT_SCREENED_AT)),
      List.of(new OpsComplianceRecordResponse.ReviewDecision(ReviewFixtures.SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE,
        ReviewFixtures.SOME_OPERATOR, ComplianceRecordFixtures.SOME_DECIDED_AT)),
      List.of(new OpsComplianceRecordResponse.KycDocument(ComplianceRecordFixtures.SOME_KYC_IDEMPOTENCY_KEY,
        ReviewFixtures.SOME_DOCUMENT_REFERENCE, ReviewFixtures.SOME_OPERATOR,
        ComplianceRecordFixtures.SOME_LINKED_AT))));
  }

  @Test
  void shouldMapAnOperatorsRefundAddressToItsOrder() {
    // given
    var request = new SetRefundAddressRequest(OTHER_REFUND_ADDRESS, SOME_OPERATOR_REFUND_REASON);

    // when
    var actual = mapper.toRefundAddressOrder("ops-refund-1", request);

    // then
    assertThat(actual).isEqualTo(SOME_REFUND_ADDRESS_ORDER);
  }

  @ParameterizedTest
  @EnumSource(com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome.class)
  void shouldMapAReviewDecisionToItsOrder(com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome outcome) {
    // given
    var request = new ReviewDecisionRequest(com.cryptoswap.exchange.api.model.ReviewOutcome.valueOf(outcome.name()),
      SOME_REVIEW_REASON);

    // when
    var actual = mapper.toReviewOrder(SOME_REVIEW_KEY, request);

    // then
    assertThat(actual).isEqualTo(reviewOrder(outcome));
  }

  @Test
  void shouldMapAKycDocumentLinkToItsOrder() {
    // given
    var request = new KycDocumentLinkRequest("kyc/passport-1.pdf", "Passport sent to support");

    // when
    var actual = mapper.toKycDocumentOrder("kyc-1", request);

    // then
    assertThat(actual).isEqualTo(new KycDocumentOrder("kyc-1", "kyc/passport-1.pdf", "Passport sent to support"));
  }

  @Test
  void shouldAnswerAKycLinkAsComplianceServiceRecordedIt() {
    // given
    var linkedAt = Instant.parse("2026-12-08T10:00:00Z");

    // when
    var actual = mapper.toResponse(new KycDocumentLink(SOME_EXCHANGE_ID, "kyc/passport-1.pdf", "ops-alice", linkedAt));

    // then
    assertThat(actual).isEqualTo(new KycDocumentLinkResponse(SOME_EXCHANGE_ID, "kyc/passport-1.pdf", "ops-alice",
      linkedAt));
  }

  @Test
  void shouldMapAReissueRequestToItsOrder() {
    // given
    var request = new ReissueActionLinkRequest(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON);

    // when
    var actual = mapper.toActionLinkOrder(SOME_REISSUE_KEY, request);

    // then
    assertThat(actual).isEqualTo(SOME_ACTION_LINK_ORDER);
  }

  @Test
  void shouldAnswerAReissueWithTheExchangeIdAndItsOutcome() {
    // when
    var actual = mapper.toReissueResponse(SOME_EXCHANGE_ID, sentReissue(UUID.randomUUID()));

    // then
    assertThat(actual).isEqualTo(new ActionLinkReissueResponse(SOME_EXCHANGE_ID, ActionLinkOutcome.SENT));
  }
}
