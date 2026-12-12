package com.cryptoswap.exchange.application.controller.guest.mapper;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.awaitingApprovalExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.confirmingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.delayedExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.finishedExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.sendingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.unapprovedRefundExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.verifyingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestFixtures.ASSETS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_LIMITS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_SEND_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.approvedExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.timedOutApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.timedOutRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.unapprovedRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.convertedReturnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellingBackExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.expiredCoolingExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_LIMITS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_SEND_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.CREATE_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createExchangeBuilder;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.refundScreened;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withConfirmingExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMovedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withRefundScreeningCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreeningCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withWaitingCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payingOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnAddressHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundUnavailableExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewReleasedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.heldExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningFailedExchange;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.api.model.ApprovalAnswer;
import com.cryptoswap.exchange.api.model.ApprovalDecision;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.FailedReason;
import com.cryptoswap.exchange.api.model.LaterDepositRefundState;
import com.cryptoswap.exchange.api.model.LaterDepositResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundFeeQuote;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.VerifyingReason;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;

class GuestMapperTest {

  @Test
  void shouldLeaveOutTheOwnStatusWithNoOverlay() {
    // when
    var actual = mapper.toResponse(createdExchange());

    // then
    assertThat(actual.ownStatus()).isNull();
  }

  @Test
  void shouldAnswerRefundPendingWithTheOwnStatusAndTheLaterDepositWantingAnAddress() {
    // given
    var exchange = withWaitingCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());
    var deposit = exchange.requireExtraDeposit(EXTRA_TRANSFER_ID);

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(List.of(actual.status(), actual.ownStatus())).containsExactly(ExchangeStatus.REFUND_PENDING,
      ExchangeStatus.EXPIRED);
    assertThat(actual.laterDeposits()).containsExactly(new LaterDepositResponse(
      mapper.toResponse(deposit.amount()), deposit.firstSeenAt(), LaterDepositRefundState.NO_REFUND_ADDRESS,
      false, null, null));
    assertThat(actual.refund()).isNull();
  }

  @Test
  void shouldShowALaterDepositBeingCheckedWhileItIsScreened() {
    // given
    var exchange = withScreeningCooldownDeposit(finishedCoolingExchange());

    // when
    var actual = mapper.toResponse(exchange).laterDeposits();

    // then
    assertThat(actual).extracting(LaterDepositResponse::state).containsExactly(LaterDepositRefundState.CHECKING);
  }

  @Test
  void shouldShowAnAddressHeldForALaterDepositInTheHoldingWallet() {
    // given
    var moved = withMovedCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());
    var held = moved.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();

    // when
    var actual = mapper.toResponse(held).laterDeposits();

    // then
    assertThat(actual).extracting(LaterDepositResponse::state).containsExactly(LaterDepositRefundState.ADDRESS_HELD);
  }

  static Stream<Exchange> exchangesWithAStoppedLaterDepositRefund() {
    var screening = withRefundScreeningCooldownDeposit(finishedCoolingExchange());
    var reference = screening.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    var deposit = screening.requireExtraDeposit(EXTRA_TRANSFER_ID);
    return Stream.of(refundScreened(screening, ScreeningDecision.HOLD, RefundFeeQuote.NOT_READ),
      refundScreened(screening, ScreeningDecision.REFUSE, RefundFeeQuote.NOT_READ),
      screening.extraDepositTimedOut(EXTRA_TRANSFER_ID, reference).exchange(),
      refundScreened(screening, ScreeningDecision.PROCEED, RefundFeeQuote.REFUSED),
      refundScreened(screening, ScreeningDecision.PROCEED, RefundFeeQuote.of(deposit.amount())));
  }

  @ParameterizedTest
  @MethodSource("exchangesWithAStoppedLaterDepositRefund")
  void shouldShowAStoppedLaterDepositRefundAsDelayed(Exchange stopped) {
    // given
    var deposit = stopped.requireExtraDeposit(EXTRA_TRANSFER_ID);
    var expected = new LaterDepositResponse(mapper.toResponse(deposit.amount()), deposit.firstSeenAt(),
      LaterDepositRefundState.REFUNDING, true, null, null);

    // when
    var actual = mapper.toResponse(stopped).laterDeposits();

    // then
    assertThat(actual).containsExactly(expected);
  }

  @Test
  void shouldNotShowALaterDepositRefundAsDelayedWhileItsScreeningIsAwaited() {
    // given
    var screening = withRefundScreeningCooldownDeposit(finishedCoolingExchange());
    var deposit = screening.requireExtraDeposit(EXTRA_TRANSFER_ID);
    var expected = new LaterDepositResponse(mapper.toResponse(deposit.amount()), deposit.firstSeenAt(),
      LaterDepositRefundState.REFUNDING, false, null, null);

    // when
    var actual = mapper.toResponse(screening).laterDeposits();

    // then
    assertThat(actual).containsExactly(expected);
  }

  @Test
  void shouldListNoLaterDepositsWithoutAny() {
    // when
    var actual = mapper.toResponse(finishedCoolingExchange()).laterDeposits();

    // then
    assertThat(actual).isNull();
  }

  @Test
  void shouldAnswerVerifyingWithTheStagesOwnStatusUnderAnOpenExtraDeposit() {
    // when
    var actual = mapper.toResponse(withConfirmingExtraDeposit(createdExchange()));

    // then
    assertThat(List.of(actual.status(), actual.ownStatus(), String.valueOf(actual.verifyingReason())))
      .containsExactly(ExchangeStatus.VERIFYING, ExchangeStatus.WAITING, "IRREGULAR_DEPOSIT");
  }

  @Test
  void shouldMapAReturnInFlightAsRefundingTheSweptAmount() {
    // when
    var actual = mapper.toResponse(returningExchange());

    // then
    assertThat(actual.refund()).isEqualTo(refundResponse(RefundState.REFUNDING, "0.5", null));
  }

  @Test
  void shouldMapAConvertedReturnWhileItsSellBackRunsAsRefundingTheSweptAmount() {
    // when
    var actual = mapper.toResponse(sellingBackExchange());

    // then
    assertThat(actual).extracting(ExchangeResponse::status, ExchangeResponse::failedReason, ExchangeResponse::refund)
      .containsExactly(ExchangeStatus.FAILED, FailedReason.EXCHANGE_FAILED,
        refundResponse(RefundState.REFUNDING, "0.5", null));
  }

  @Test
  void shouldMapAStoppedSellBackAsAFailedExchangeThatIsDelayed() {
    // when
    var actual = mapper.toResponse(sellBackTimedOutExchange());

    // then
    assertThat(actual).extracting(ExchangeResponse::status, ExchangeResponse::delayed)
      .containsExactly(ExchangeStatus.FAILED, true);
  }

  @Test
  void shouldMapAConvertedReturnWithNoAddressAsAskingForOne() {
    // when
    var actual = mapper.toResponse(convertedReturnAddressMissingExchange());

    // then
    assertThat(actual.refund()).isEqualTo(refundResponse(RefundState.NO_REFUND_ADDRESS));
  }

  @Test
  void shouldMapACompletedReturnAsRefundedWithWhatTheGuestReceivedAndItsHash() {
    // when
    var actual = mapper.toResponse(returnPostedExchange());

    // then
    assertThat(actual.refund()).isEqualTo(refundResponse(RefundState.REFUNDED, "0.49998", SOME_RETURN_HASH));
  }

  @Test
  void shouldMapAReturnWithNoAddressAsAskingForOne() {
    // when
    var actual = mapper.toResponse(returnAddressMissingExchange());

    // then
    assertThat(actual.refund()).isEqualTo(refundResponse(RefundState.NO_REFUND_ADDRESS));
  }

  @Test
  void shouldMapAnAddressHeldAfterTheMoveAsHeld() {
    // when
    var actual = mapper.toResponse(holdingHeldExchange());

    // then
    assertThat(actual.refund()).isEqualTo(refundResponse(RefundState.ADDRESS_HELD));
  }

  @Test
  void shouldAskForAnAddressAgainOnceAHeldOneIsRefused() {
    // when
    var actual = mapper.toResponse(holdingRefusedExchange());

    // then
    assertThat(actual.refund()).isEqualTo(refundResponse(RefundState.NO_REFUND_ADDRESS));
  }

  @Test
  void shouldMapAHeldAddressAsHeldWithoutAskingForAnother() {
    // when
    var actual = mapper.toResponse(returnAddressHeldExchange());

    // then
    assertThat(actual.refund()).isEqualTo(refundResponse(RefundState.ADDRESS_HELD));
  }

  @Test
  void shouldMapAFailedReturnAsAFailedExchangeThatIsDelayed() {
    // when
    var actual = mapper.toResponse(returnTimedOutExchange());

    // then
    assertThat(actual).extracting(ExchangeResponse::status, ExchangeResponse::failedReason,
      ExchangeResponse::delayed).containsExactly(ExchangeStatus.FAILED, FailedReason.EXCHANGE_FAILED, true);
  }

  private final GuestMapper mapper = Mappers.getMapper(GuestMapper.class);

  @Test
  void shouldMapEveryAssetWithItsNetworkAndDecimals() {
    // when
    var actual = Arrays.stream(Asset.values()).map(mapper::toAssetResponse).toList();

    // then
    assertThat(actual).isEqualTo(ASSETS_RESPONSE);
  }

  @Test
  void shouldMapAPair() {
    // when
    var actual = mapper.toResponse(BTC_ETH);

    // then
    assertThat(actual).isEqualTo(new PairResponse(com.cryptoswap.exchange.api.model.Asset.BTC,
      com.cryptoswap.exchange.api.model.Asset.ETH));
  }

  @Test
  void shouldMapThePairsLimits() {
    // when
    var actual = mapper.toResponse(BTC_ETH, BTC_ETH_LIMITS);

    // then
    assertThat(actual).isEqualTo(BTC_ETH_LIMITS_RESPONSE);
  }

  @Test
  void shouldMapAnEstimate() {
    // when
    var actual = mapper.toResponse(BTC_ETH_SEND_ESTIMATE);

    // then
    assertThat(actual).isEqualTo(BTC_ETH_SEND_ESTIMATE_RESPONSE);
  }

  @Test
  void shouldWriteAnAmountWithoutAnExponent() {
    // when
    var actual = mapper.toResponse(new com.cryptoswap.exchange.domain.common.model.CryptoAmount(
      new BigDecimal("6000.000"), Asset.USDT));

    // then
    assertThat(actual).isEqualTo(new CryptoAmountResponse("6000", com.cryptoswap.exchange.api.model.Asset.USDT));
  }

  @Test
  void shouldMapTheRequestsAsset() {
    // when
    var actual = mapper.toDomain(com.cryptoswap.exchange.api.model.Asset.USDC);

    // then
    assertThat(actual).isEqualTo(Asset.USDC);
  }

  @Test
  void shouldMapTheRequestsSide() {
    // when
    var actual = mapper.toDomain(com.cryptoswap.exchange.api.model.Side.RECEIVE);

    // then
    assertThat(actual).isEqualTo(Side.RECEIVE);
  }

  @Test
  void shouldMapAnExchangeToWhatAGuestSees() {
    // given
    var exchange = createdExchange();

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(exchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE));
  }

  @Test
  void shouldMapAnExchangeInConfirmingWithItsDepositButNotItsTransferId() {
    // given
    var exchange = confirmingExchange();

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(
      confirmingExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE, SOME_TRANSACTION_HASH, 1));
  }

  @Test
  void shouldMapAHeldExchangeWithTheReasonItIsInVerifying() {
    // given
    var exchange = heldExchange();

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(
      verifyingExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE, SOME_TRANSACTION_HASH));
  }

  @Test
  void shouldMapAReleasedExchangeAsVerifyingUntilItMovesOn() {
    // when
    var actual = mapper.toResponse(reviewReleasedExchange());

    // then
    assertThat(actual).isEqualTo(
      verifyingExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE, SOME_TRANSACTION_HASH));
  }

  @Test
  void shouldMapARefundAfterAReviewAsFailedWithTheReviewAsTheReason() {
    // when
    var actual = mapper.toResponse(reviewRefundingExchange());

    // then
    assertThat(actual.status()).isEqualTo(ExchangeStatus.FAILED);
    assertThat(actual.failedReason()).isEqualTo(FailedReason.REVIEW_REFUSED);
    assertThat(actual.refund()).isEqualTo(refundResponse(RefundState.REFUNDING, "0.4999", null));
  }

  @Test
  void shouldMapAnExchangeWaitingForAnOperatorAsDelayed() {
    // given
    var exchange = screeningFailedExchange();

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(
      delayedExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE, SOME_TRANSACTION_HASH));
  }

  @Test
  void shouldMapAnExchangeBeingPaidOutWithNoPayoutYet() {
    // given
    var exchange = payingOutExchange();

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(
      sendingExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE, SOME_TRANSACTION_HASH, false));
  }

  @Test
  void shouldMapAnExchangeWhosePayoutFailedAsDelayedWithNoPayout() {
    // given
    var exchange = payoutRefusedExchange();

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(
      sendingExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE, SOME_TRANSACTION_HASH, true));
  }

  @Test
  void shouldMapAFinishedExchangeWithItsPayoutHashAndTheAmountReceived() {
    // given
    var exchange = payoutPostedExchange();

    // when
    var actual = mapper.toResponse(exchange);

    // then
    assertThat(actual).isEqualTo(finishedExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, SOME_PAYOUT_HASH, "8.07430021"));
  }

  @Test
  void shouldMapAnExchangeWhoseRefundIsInFlightWithTheReasonAndTheAmountSent() {
    // when
    var actual = mapper.toResponse(refundingExchange());

    // then
    assertThat(actual).isEqualTo(refundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, ExchangeStatus.FAILED, refundResponse(RefundState.REFUNDING, "0.4999", null), false));
  }

  @Test
  void shouldMapARefundedExchangeWithTheRefundsHash() {
    // when
    var actual = mapper.toResponse(refundPostedExchange());

    // then
    assertThat(actual).isEqualTo(refundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, ExchangeStatus.REFUNDED, refundResponse(RefundState.REFUNDED, "0.4999",
        SOME_REFUND_HASH),
      false));
  }

  @Test
  void shouldMapARefundThatFailedAsDelayed() {
    // when
    var actual = mapper.toResponse(refundRefusedExchange());

    // then
    assertThat(actual).isEqualTo(refundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, ExchangeStatus.FAILED, refundResponse(RefundState.REFUNDING, "0.4999", null), true));
  }

  @Test
  void shouldMapAnUnrequestedRefundAsDelayedWithNoAmount() {
    // when
    var actual = mapper.toResponse(refundUnrequestedExchange());

    // then
    assertThat(actual).isEqualTo(refundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, ExchangeStatus.FAILED, refundResponse(RefundState.REFUNDING), true));
  }

  @Test
  void shouldMapNothingToRefundAsNotDelayed() {
    // when
    var actual = mapper.toResponse(refundUnavailableExchange());

    // then
    assertThat(actual).isEqualTo(refundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, ExchangeStatus.FAILED, refundResponse(RefundState.NOTHING_TO_REFUND), false));
  }

  @Test
  void shouldMapAnExchangeWaitingForItsRefundAddressAsRefundPending() {
    // when
    var actual = mapper.toResponse(refundAddressMissingExchange());

    // then
    assertThat(actual).isEqualTo(refundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, ExchangeStatus.REFUND_PENDING, refundResponse(RefundState.NO_REFUND_ADDRESS), false));
  }

  @Test
  void shouldAskForARefundAddressOnceTheDepositMovedToTheHoldingWallet() {
    // when
    var actual = mapper.toResponse(holdingPostedExchange());

    // then
    assertThat(actual).isEqualTo(refundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, ExchangeStatus.REFUND_PENDING, refundResponse(RefundState.NO_REFUND_ADDRESS), false));
  }

  @Test
  void shouldNotAskForARefundAddressWhileAFailedMoveWaitsForAnOperator() {
    // when
    var actual = mapper.toResponse(holdingMoveTimedOutExchange());

    // then
    assertThat(actual).isEqualTo(refundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, ExchangeStatus.REFUND_PENDING, refundResponse(RefundState.REFUNDING), true));
  }

  @Test
  void shouldMapARefundAddressGivenAsRefundingWithNoAmountYet() {
    // when
    var actual = mapper.toResponse(refundAddressGivenExchange());

    // then
    assertThat(actual).isEqualTo(refundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, ExchangeStatus.REFUND_PENDING, refundResponse(RefundState.REFUNDING), false));
  }

  @Test
  void shouldMapAnExchangeAwaitingApprovalWithTheNewEstimateAndTheDeadline() {
    // when
    var actual = mapper.toResponse(awaitingApprovalExchange());

    // then
    assertThat(actual).isEqualTo(awaitingApprovalExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, SOME_APPROVAL_DEADLINE, null));
  }

  @Test
  void shouldMapTheGuestsAnswerOnceGiven() {
    // when
    var actual = mapper.toResponse(approvedExchange());

    // then
    assertThat(actual).isEqualTo(awaitingApprovalExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, SOME_APPROVAL_DEADLINE, ApprovalAnswer.APPROVED));
  }

  @Test
  void shouldMapNoAnswerWhenTheTimeRanOut() {
    // when
    var actual = mapper.toResponse(timedOutApprovalExchange());

    // then
    assertThat(actual).isEqualTo(awaitingApprovalExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, SOME_APPROVAL_DEADLINE, null));
  }

  @Test
  void shouldMapADeclinedExchangeAsRefundPendingWithTheReasonAndNoApproval() {
    // when
    var actual = mapper.toResponse(unapprovedRefundingExchange());

    // then
    assertThat(actual).isEqualTo(unapprovedRefundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, FailedReason.ESTIMATE_DECLINED, refundResponse(RefundState.REFUNDING, "0.4999", null)));
  }

  @Test
  void shouldMapAnUnansweredExchangeAsRefundPendingWithTheReason() {
    // when
    var actual = mapper.toResponse(timedOutRefundingExchange());

    // then
    assertThat(actual).isEqualTo(unapprovedRefundExchangeResponse(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE,
      SOME_TRANSACTION_HASH, FailedReason.APPROVAL_TIMED_OUT, refundResponse(RefundState.REFUNDING, "0.4999", null)));
  }

  @ParameterizedTest
  @EnumSource(ApprovalDecision.class)
  void shouldTakeEachDecisionAsTheGuestsAnswer(ApprovalDecision decision) {
    // when
    var actual = mapper.toDomain(decision);

    // then
    assertThat(actual.isGuestAnswer()).isTrue();
  }

  @ParameterizedTest
  @EnumSource(VerifyingReason.class)
  void shouldMapEveryVerifyingReasonByName(VerifyingReason reason) {
    // when
    var actual = mapper.toResponse(reason);

    // then
    assertThat(actual).isEqualTo(com.cryptoswap.exchange.api.model.VerifyingReason.valueOf(reason.name()));
  }

  @ParameterizedTest
  @EnumSource(Exchange.Status.class)
  void shouldMapEveryStatusByName(Exchange.Status status) {
    // when
    var actual = mapper.toResponse(status);

    // then
    assertThat(actual.name()).isEqualTo(status.name());
  }

  @Test
  void shouldMapARequestToACreationOnTheWebChannelWithTheSecretHashed() {
    // when
    var actual = mapper.toCommand(SOME_IDEMPOTENCY_KEY, CREATE_EXCHANGE_REQUEST);

    // then
    assertThat(actual).isEqualTo(CREATE_EXCHANGE);
  }

  @Test
  void shouldMapARequestWithNoOptionalFields() {
    // given
    var request = createExchangeRequestBuilder().refundAddress(null).email(null).build();

    // when
    var actual = mapper.toCommand(SOME_IDEMPOTENCY_KEY, request);

    // then
    assertThat(actual).isEqualTo(createExchangeBuilder().refundAddress(null).email(null).build());
  }
}
