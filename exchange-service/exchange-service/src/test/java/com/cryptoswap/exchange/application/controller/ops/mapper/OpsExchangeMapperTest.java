package com.cryptoswap.exchange.application.controller.ops.mapper;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.expiredCoolingExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_TIME;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withClosedAndDroppedExtraDepositRefused;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMovedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withPostedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreeningCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_REASON;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.COMPLETED_HOLDING_MOVE_RESPONSE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.COMPLETED_SWEEP_RESPONSE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.FIRST_ORDER_FAILED_RESPONSE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.FIRST_ORDER_PART_FILLED_RESPONSE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.HOLDING_REFUND_IN_FLIGHT_RESPONSE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SECOND_ORDER_FILLED_RESPONSE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_EXCHANGE_SUMMARY;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTED_AT;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_ID;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.TWO_ORDERS_PAYOUT_RESPONSE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.depositPosting;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.exchangeResponseOf;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.fullComplianceRecord;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.twoOrdersPaidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RECOVERY_KEY;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RECOVERY_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_OPERATOR_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_ACTION_LINK_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_KEY;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_REASON;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.sentReissue;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_KEY;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_REASON;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewOrder;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.ComplianceRecordFixtures;
import com.cryptoswap.compliance.api.model.ReviewFixtures;
import com.cryptoswap.exchange.api.model.ActionLinkOutcome;
import com.cryptoswap.exchange.api.model.ActionLinkReissueResponse;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.ComplianceReviewOutcome;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.EntrySide;
import com.cryptoswap.exchange.api.model.ExchangeStage;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExtraDepositKind;
import com.cryptoswap.exchange.api.model.ExtraDepositStatus;
import com.cryptoswap.exchange.api.model.HeldRefundAddressDecisionRequest;
import com.cryptoswap.exchange.api.model.KycDocumentLinkRequest;
import com.cryptoswap.exchange.api.model.KycDocumentLinkResponse;
import com.cryptoswap.exchange.api.model.LedgerAccount;
import com.cryptoswap.exchange.api.model.OpsComplianceRecordResponse;
import com.cryptoswap.exchange.api.model.OpsDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeSummaryResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositOrderKind;
import com.cryptoswap.exchange.api.model.OpsExtraDepositOrderResponse;
import com.cryptoswap.exchange.api.model.OpsPostingEntryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingResponse;
import com.cryptoswap.exchange.api.model.RecoveryOrderRequest;
import com.cryptoswap.exchange.api.model.ReissueActionLinkRequest;
import com.cryptoswap.exchange.api.model.ReviewDecisionRequest;
import com.cryptoswap.exchange.api.model.ScreeningDecision;
import com.cryptoswap.exchange.api.model.ScreeningResult;
import com.cryptoswap.exchange.api.model.SetRefundAddressRequest;
import com.cryptoswap.exchange.api.model.Side;
import com.cryptoswap.exchange.api.model.StageHistoryResponse;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentLink;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryOrder;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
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
      SOME_RECIPIENT_ADDRESS, SOME_REFUND_ADDRESS, null, SOME_DEPOSIT_DEADLINE, SOME_CREATION_TIME, false,
      new OpsDepositResponse(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, HALF_A_BITCOIN, 2, 2), List.of(), List.of(),
      List.of(new StageHistoryResponse(ExchangeStage.AWAITING_DEPOSIT, SOME_CREATION_TIME, "system", null),
        new StageHistoryResponse(ExchangeStage.DEPOSIT_CONFIRMING, SOME_DEPOSIT_TIME, "system", null),
        new StageHistoryResponse(ExchangeStage.DEPOSIT_CONFIRMED, SOME_DEPOSIT_TIME, "system", null)),
      ExchangeStatus.CONFIRMING, List.of()));
  }

  @Test
  void shouldListAnOperatorsOrderStillPendingOnAnOpenExtraDeposit() {
    // given
    var posted = withPostedExtraDeposit(createdExchange());
    var depositId = posted.extraDeposits().getFirst().publicId();
    var order = new ExtraDepositOrder(ExtraDepositOrderKind.RETURN, "order-1", "0xdestination", "Guest asked",
      "alice", cryptoAmount("0.001", com.cryptoswap.exchange.domain.common.model.Asset.ETH),
      Instant.parse("2026-12-11T10:00:00Z"), false);
    var exchange = posted.orderExtraDeposit(depositId, order, SOME_DEPOSIT_CLOCK).exchange();

    // when
    var actual = mapper.toResponse(exchange).extraDeposits().getFirst();

    // then
    assertThat(actual.open()).isTrue();
    assertThat(actual.pendingOrder()).isEqualTo(new OpsExtraDepositOrderResponse(OpsExtraDepositOrderKind.RETURN,
      "0xdestination", "Guest asked", "alice", new CryptoAmountResponse("0.001", Asset.ETH),
      Instant.parse("2026-12-11T10:00:00Z")));
  }

  @Test
  void shouldShowTheDropOfARecordAnOperatorClosed() {
    // given
    var exchange = withClosedAndDroppedExtraDepositRefused(createdExchange());
    var record = exchange.requireExtraDeposit(EXTRA_TRANSFER_ID);

    // when
    var actual = mapper.toResponse(exchange).extraDeposits().getFirst();

    // then
    assertThat(List.of(actual.closed(), actual.status(), actual.droppedAt(), actual.retryOffered(), actual.open()))
      .isEqualTo(List.of(true, ExtraDepositStatus.DROP_POSTING_FAILED, Objects.requireNonNull(record.droppedAt()),
        true, false));
  }

  @Test
  void shouldListTheExtraDepositsAndTheStagesOwnStatusUnderTheOverlay() {
    // given
    var exchange = withPostedExtraDeposit(createdExchange());

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(exchangeResponseOf(exchange));
    assertThat(List.of(actual.status(), actual.ownStatus()))
      .containsExactly(ExchangeStatus.VERIFYING, ExchangeStatus.WAITING);
  }

  @Test
  void shouldListADepositInTheHoldingWalletWithItsMoveUnderRefundPending() {
    // given
    var exchange = withMovedCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(exchangeResponseOf(exchange));
    assertThat(List.of(actual.status(), actual.ownStatus()))
      .containsExactly(ExchangeStatus.REFUND_PENDING, ExchangeStatus.EXPIRED);
  }

  @Test
  void shouldListACooldownDepositUnderTheExchangesOwnStatus() {
    // given
    var exchange = withScreeningCooldownDeposit(finishedCoolingExchange());

    // when
    var actual = mapper.toResponse(exchange);

    // then
    var listed = actual.extraDeposits().getFirst();
    assertThat(actual).isEqualTo(exchangeResponseOf(exchange));
    assertThat(listed.kind()).isEqualTo(ExtraDepositKind.COOLDOWN);
    assertThat(listed.status()).isEqualTo(ExtraDepositStatus.SCREENING_TRIGGERED);
    assertThat(listed.open()).isFalse();
    assertThat(actual.status()).isEqualTo(ExchangeStatus.FINISHED);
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
    assertThat(actual).isEqualTo(exchangeResponseOf(exchange,
      List.of(FIRST_ORDER_PART_FILLED_RESPONSE, SECOND_ORDER_FILLED_RESPONSE),
      List.of(COMPLETED_SWEEP_RESPONSE, TWO_ORDERS_PAYOUT_RESPONSE)));
  }

  @Test
  void shouldMapAFailedVenueOrderWithItsReason() {
    // given
    var exchange = firstOrderSettledExchange(FAILED_ORDER);

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(exchangeResponseOf(exchange, List.of(FIRST_ORDER_FAILED_RESPONSE),
      List.of(COMPLETED_SWEEP_RESPONSE)));
  }

  @Test
  void shouldMapTheMoveToTheHoldingWalletAndTheRefundFromIt() {
    // given
    var exchange = holdingRefundingExchange();

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(exchangeResponseOf(exchange, List.of(),
      List.of(COMPLETED_HOLDING_MOVE_RESPONSE, HOLDING_REFUND_IN_FLIGHT_RESPONSE)));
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
        ComplianceRecordFixtures.SOME_SCREENED_AT, SOME_EXCHANGE_ID + ":RECIPIENT_ADDRESS")),
      List.of(new OpsComplianceRecordResponse.DepositScreening(SOME_EXCHANGE_ID + ":DEPOSIT_SCREENING_TRIGGERED",
        ComplianceRecordFixtures.SOME_DEPOSIT_ADDRESS, ComplianceRecordFixtures.SOME_TRANSACTION_HASH,
        HALF_A_BITCOIN, ScreeningResult.FLAGGED, ScreeningDecision.HOLD,
        ComplianceRecordFixtures.SOME_DEPOSIT_SCREENED_AT)),
      List.of(new OpsComplianceRecordResponse.ReviewDecision(ReviewFixtures.SOME_IDEMPOTENCY_KEY,
        ComplianceReviewOutcome.RELEASE, ReviewFixtures.SOME_OPERATOR, ComplianceRecordFixtures.SOME_DECIDED_AT, null)),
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

  @ParameterizedTest
  @EnumSource(com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOutcome.class)
  void shouldMapADecisionOnAHeldAddressToItsOrder(
    com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOutcome outcome) {
    // given
    var request = new HeldRefundAddressDecisionRequest(
      com.cryptoswap.exchange.api.model.HeldRefundAddressOutcome.valueOf(outcome.name()), SOME_REFUND_ADDRESS,
      SOME_HELD_ADDRESS_REASON);

    // when
    var actual = mapper.toHeldRefundAddressOrder(SOME_HELD_ADDRESS_KEY, request);

    // then
    assertThat(actual).isEqualTo(new HeldRefundAddressOrder(SOME_HELD_ADDRESS_KEY, outcome, SOME_REFUND_ADDRESS,
      SOME_HELD_ADDRESS_REASON));
  }

  @Test
  void shouldShowAHeldRefundAddress() {
    // given
    var held = holdingHeldExchange();

    // when
    var actual = mapper.toResponse(held);

    // then
    assertThat(actual).isEqualTo(exchangeResponseOf(held));
  }

  @ParameterizedTest
  @EnumSource(com.cryptoswap.exchange.domain.exchange.model.core.RecoveryAction.class)
  void shouldMapARecoveryRequestToItsOrder(com.cryptoswap.exchange.domain.exchange.model.core.RecoveryAction action) {
    // given
    var request = new RecoveryOrderRequest(com.cryptoswap.exchange.api.model.RecoveryAction.valueOf(action.name()),
      SOME_RECOVERY_REASON);

    // when
    var actual = mapper.toRecoveryOrder(SOME_RECOVERY_KEY, request);

    // then
    assertThat(actual).isEqualTo(new RecoveryOrder(SOME_RECOVERY_KEY, action, SOME_RECOVERY_REASON));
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
