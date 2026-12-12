package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.unapprovedRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SHORTFALL_REASON;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SHORT_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SELL_BACK_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SHORTFALL;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SURPLUS;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellingBackExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallOrigin;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallPendingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingReference;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_ADDRESS_COOLDOWN;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_START;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_START_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_KEEPING_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.addressKeptExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.releasedExchange;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DROP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DROP_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.droppedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_RECEIVE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.CREATE_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.NEW_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_ACTION_SECRET_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_TIME;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXPIRY_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXPIRY_TIME;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.firstSeenBy;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.COMPLETED_HOLDING_MOVE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.FAILED_HOLDING_MOVE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_REASON;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_REFUSAL;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_RELEASE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_DELAY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUND_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_MOVED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.ethRefundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingClaimedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMovedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMovingExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.tokenRefundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAID_OUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FAILURE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FEE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_VENUE_FEES;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payingOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.COMPLETED_RETURN;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_HELD_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURNED;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_FEE;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_LEFTOVER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnAddressHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returningExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnPostingReference;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundUnavailableExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.screenedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningCompletedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningStoppedExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REFUND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_RELEASE_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_KEY;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_REASON;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_TIME;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewOrder;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewReleasedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIME;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.heldExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screened;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.FAILED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIME;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.creditFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.creditedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.creditingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepEntered;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.swept;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweptExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_SECOND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.UNFILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.ordering;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.secondOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderRequested;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderSettled;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exceptions.ExchangeStateMachineException;
import com.cryptoswap.exchange.domain.exceptions.HeldRefundAddressNotOpenException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.ReviewNotOpenException;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundAddressGiven;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ReviewDecided;
import com.cryptoswap.exchange.domain.exchange.model.events.SellBackPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnSurplusPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffDue;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class ExchangeTest {

  @Nested
  class WhenCreated {

    @Test
    void shouldBeInWaitingWithItsDeadlineAndAskForItsWorkflow() {
      // given
      var expectedExchange = Exchange.builder()
        .publicId(SOME_EXCHANGE_ID)
        .version(null)
        .channel(Channel.WEB)
        .idempotencyKey(SOME_IDEMPOTENCY_KEY)
        .pair(BTC_ETH)
        .side(Side.SEND)
        .sendAmount(cryptoAmount("0.5", Asset.BTC))
        .receiveAmount(cryptoAmount("9.93905", Asset.ETH))
        .recipientAddress(SOME_RECIPIENT_ADDRESS)
        .refundAddress(SOME_REFUND_ADDRESS)
        .email(SOME_EMAIL)
        .actionSecretHash(SOME_ACTION_SECRET_HASH)
        .depositAddress(SOME_DEPOSIT_ADDRESS)
        .depositDeadline(SOME_DEPOSIT_DEADLINE)
        .deposit(null)
        .sweep(null)
        .venueOrders(List.of())
        .refundAddressOrders(List.of())
        .refusedPostings(List.of())
        .recoveries(List.of())
        .heldRefundAddressOrders(List.of())
        .depositCandidates(List.of())
        .extraDeposits(List.of())
        .creationIpKey(SOME_IP_KEY)
        .createdAt(SOME_CREATION_TIME)
        .stageHistory(List.of(StageHistory.newStage(Exchange.Stage.AWAITING_DEPOSIT, SOME_CREATION_TIME)))
        .id(UUID.randomUUID())
        .build();
      var expected = new ExchangeChangeResult(expectedExchange,
        new ExchangeCreated(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE));

      // when
      var actual = Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, SOME_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().ignoringFields("exchange.id").isEqualTo(expected);
    }

    @Test
    void shouldTakeTheAmountsFromTheEstimateOnTheSideEntered() {
      // given
      var created = new NewExchange(SOME_EXCHANGE_ID, CREATE_EXCHANGE, BTC_ETH_RECEIVE_ESTIMATE, SOME_DEPOSIT_ADDRESS,
        SOME_IP_KEY);
      var expected = new Amounts(Side.RECEIVE, cryptoAmount("0.50306588", Asset.BTC), cryptoAmount("10", Asset.ETH));

      // when
      var actual = Exchange.createNew(created, SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();

      // then
      assertThat(new Amounts(actual.side(), actual.sendAmount(), actual.receiveAmount())).isEqualTo(expected);
    }

    @Test
    void shouldKeepTimesToTheMicrosecond() {
      // given
      var clock = Clock.fixed(Instant.parse("2026-12-02T10:15:30.123456789Z"), ZoneOffset.UTC);
      var expected = new Times(Instant.parse("2026-12-02T10:15:30.123456Z"),
        Instant.parse("2026-12-03T10:15:30.123456Z"));

      // when
      var actual = Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, clock).exchange();

      // then
      assertThat(new Times(actual.createdAt(), actual.depositDeadline())).isEqualTo(expected);
    }

    @Test
    void shouldHaveATimeOrderedInternalId() {
      // when
      var actual = createdExchange();

      // then
      assertThat(actual.id().version()).isEqualTo(7);
    }

    @Test
    void shouldShowStatusWaiting() {
      // when
      var actual = createdExchange().status();

      // then
      assertThat(actual).isEqualTo(Exchange.Status.WAITING);
    }

    @Test
    void shouldNameItsPublicIdAsItsIdentifier() {
      // when
      var actual = createdExchange().getIdentifier();

      // then
      assertThat(actual).isEqualTo(SOME_EXCHANGE_ID);
    }
  }

  @Nested
  class CreationIpKeyTests {

    @Test
    void shouldCarryTheIpKeyOfItsCreation() {
      // when
      var actual = createdExchange().creationIpKey();

      // then
      assertThat(actual).isEqualTo(SOME_IP_KEY);
    }

    @Test
    void shouldClearTheIpKeyWhenItsFirstDepositIsRecorded() {
      // when
      var actual = confirmingExchange().creationIpKey();

      // then
      assertThat(actual).isNull();
    }

    @Test
    void shouldClearTheIpKeyWhenItExpires() {
      // when
      var actual = expiredExchange().creationIpKey();

      // then
      assertThat(actual).isNull();
    }

    @Test
    void shouldCarryNoIpKeyAfterALateDeposit() {
      // given
      var expired = expiredExchange();

      // when
      var actual = new ExchangeStateUpdater().apply(expired,
        expired.depositSteps(seenDeposit(0), REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_EXPIRY_CLOCK))
        .getLast().exchange();

      // then
      assertThat(actual.creationIpKey()).isNull();
    }

    @Test
    void shouldNotCarryTheIpKeyAgainWhenADroppedDepositReturnsItToWaiting() {
      // when
      var actual = droppedExchange();

      // then
      assertThat(actual).extracting(Exchange::getCurrentState, Exchange::creationIpKey)
        .containsExactly(Exchange.Stage.AWAITING_DEPOSIT, null);
    }

    @Test
    void shouldNeverShowTheIpKeyInItsText() {
      // when
      var actual = createdExchange().toString();

      // then
      assertThat(actual).doesNotContain(SOME_IP_KEY.value()).contains("IpKey[hidden]");
    }
  }

  @Nested
  class ExchangeIdTests {

    @Test
    void shouldBeARandomUuid() {
      // when
      var actual = Exchange.newExchangeId();

      // then
      assertThat(new VersionAndVariant(actual.version(), actual.variant())).isEqualTo(new VersionAndVariant(4, 2));
    }

    @Test
    void shouldNotRepeat() {
      // given
      var first = Exchange.newExchangeId();

      // when
      var actual = Exchange.newExchangeId();

      // then
      assertThat(actual).isNotEqualTo(first);
    }
  }

  @Nested
  class StageToStatusTests {

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldMapEveryStageToExactlyOneStatus(Exchange.Stage stage) {
      // when
      var actual = stage.status();

      // then
      assertThat(actual).isNotNull();
    }

    @Test
    void shouldMapEachStageToItsStatus() {
      // given
      var expected = Map.ofEntries(Map.entry(Exchange.Stage.AWAITING_DEPOSIT, Exchange.Status.WAITING),
        Map.entry(Exchange.Stage.DEPOSIT_CONFIRMING, Exchange.Status.CONFIRMING),
        Map.entry(Exchange.Stage.DEPOSIT_CONFIRMED, Exchange.Status.CONFIRMING),
        Map.entry(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED, Exchange.Status.CONFIRMING),
        Map.entry(Exchange.Stage.DEPOSIT_POSTING_COMPLETED, Exchange.Status.CONFIRMING),
        Map.entry(Exchange.Stage.DEPOSIT_POSTING_FAILED, Exchange.Status.CONFIRMING),
        Map.entry(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED, Exchange.Status.CONFIRMING),
        Map.entry(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Status.CONFIRMING),
        Map.entry(Exchange.Stage.DEPOSIT_SCREENING_FAILED, Exchange.Status.CONFIRMING),
        Map.entry(Exchange.Stage.DEPOSIT_HELD, Exchange.Status.VERIFYING),
        Map.entry(Exchange.Stage.DEPOSIT_RELEASED, Exchange.Status.VERIFYING),
        Map.entry(Exchange.Stage.DEPOSIT_REFUSED, Exchange.Status.VERIFYING),
        Map.entry(Exchange.Stage.SWEEP_TRIGGERED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.SWEEP_COMPLETED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.SWEEP_FAILED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.VENUE_CREDIT_TRIGGERED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.VENUE_CREDIT_COMPLETED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.VENUE_CREDIT_FAILED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.SWEEP_POSTING_TRIGGERED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.SWEEP_POSTING_COMPLETED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.SWEEP_POSTING_FAILED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.VENUE_ORDER_TRIGGERED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.VENUE_ORDER_COMPLETED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.VENUE_ORDER_FAILED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.VENUE_ORDER_POSTING_FAILED, Exchange.Status.EXCHANGING),
        Map.entry(Exchange.Stage.PAYOUT_TRIGGERED, Exchange.Status.SENDING),
        Map.entry(Exchange.Stage.PAYOUT_COMPLETED, Exchange.Status.FINISHED),
        Map.entry(Exchange.Stage.PAYOUT_FAILED, Exchange.Status.SENDING),
        Map.entry(Exchange.Stage.PAYOUT_POSTING_TRIGGERED, Exchange.Status.FINISHED),
        Map.entry(Exchange.Stage.PAYOUT_POSTING_COMPLETED, Exchange.Status.FINISHED),
        Map.entry(Exchange.Stage.PAYOUT_POSTING_FAILED, Exchange.Status.FINISHED),
        Map.entry(Exchange.Stage.REFUND_TRIGGERED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.REFUND_FAILED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.REFUND_UNAVAILABLE, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.REFUND_ADDRESS_MISSING, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.HOLDING_MOVE_TRIGGERED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.HOLDING_MOVE_COMPLETED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.HOLDING_MOVE_FAILED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.HOLDING_POSTING_TRIGGERED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.HOLDING_POSTING_COMPLETED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.HOLDING_POSTING_FAILED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.HOLDING_REFUND_TRIGGERED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.VENUE_RETURN_ADDRESS_MISSING, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.REFUND_SCREENING_TRIGGERED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.REFUND_SCREENING_COMPLETED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.REFUND_SCREENING_FAILED, Exchange.Status.REFUND_PENDING),
        Map.entry(Exchange.Stage.VENUE_RETURN_TRIGGERED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_RETURN_FAILED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_RETURN_COMPLETED, Exchange.Status.REFUNDED),
        Map.entry(Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED, Exchange.Status.REFUNDED),
        Map.entry(Exchange.Stage.VENUE_RETURN_POSTING_COMPLETED, Exchange.Status.REFUNDED),
        Map.entry(Exchange.Stage.VENUE_RETURN_POSTING_FAILED, Exchange.Status.REFUNDED),
        Map.entry(Exchange.Stage.AWAITING_APPROVAL, Exchange.Status.AWAITING_APPROVAL),
        Map.entry(Exchange.Stage.REFUND_COMPLETED, Exchange.Status.REFUNDED),
        Map.entry(Exchange.Stage.REFUND_POSTING_TRIGGERED, Exchange.Status.REFUNDED),
        Map.entry(Exchange.Stage.REFUND_POSTING_COMPLETED, Exchange.Status.REFUNDED),
        Map.entry(Exchange.Stage.REFUND_POSTING_FAILED, Exchange.Status.REFUNDED),
        Map.entry(Exchange.Stage.VENUE_SELL_BACK_TRIGGERED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_SELL_BACK_COMPLETED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_SELL_BACK_FAILED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_SELL_BACK_POSTING_TRIGGERED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_RETURN_SHORTFALL_TRIGGERED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_RETURN_SHORTFALL_COMPLETED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_COMPLETED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED, Exchange.Status.FAILED),
        Map.entry(Exchange.Stage.EXPIRED, Exchange.Status.EXPIRED));

      // when
      var actual = Arrays.stream(Exchange.Stage.values())
        .collect(Collectors.toMap(stage -> stage, Exchange.Stage::status));

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldMarkOnlyFinishedAndRefundedFinal() {
      // when
      var actual = Arrays.stream(Exchange.Status.values()).filter(Exchange.Status::isFinalState)
        .collect(Collectors.toSet());

      // then
      assertThat(actual).containsOnly(Exchange.Status.FINISHED, Exchange.Status.REFUNDED);
    }
  }

  @Nested
  class TransitionTests {

    private static final Set<StateMachine.Transition<Exchange.Stage>> LISTED = Set.of(
      new StateMachine.Transition<>(Exchange.Stage.AWAITING_DEPOSIT, Exchange.Stage.DEPOSIT_CONFIRMING),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_CONFIRMING, Exchange.Stage.DEPOSIT_CONFIRMED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_CONFIRMING, Exchange.Stage.AWAITING_DEPOSIT),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_CONFIRMED, Exchange.Stage.DEPOSIT_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED, Exchange.Stage.DEPOSIT_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED, Exchange.Stage.DEPOSIT_POSTING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_POSTING_FAILED, Exchange.Stage.DEPOSIT_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_POSTING_COMPLETED,
        Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED,
        Exchange.Stage.DEPOSIT_SCREENING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED,
        Exchange.Stage.DEPOSIT_SCREENING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_FAILED,
        Exchange.Stage.DEPOSIT_SCREENING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.DEPOSIT_HELD),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_HELD, Exchange.Stage.DEPOSIT_RELEASED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_HELD, Exchange.Stage.DEPOSIT_REFUSED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_RELEASED, Exchange.Stage.SWEEP_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_RELEASED, Exchange.Stage.SWEEP_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_RELEASED, Exchange.Stage.AWAITING_APPROVAL),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_RELEASED, Exchange.Stage.REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_RELEASED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_RELEASED, Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_RELEASED, Exchange.Stage.REFUND_ADDRESS_MISSING),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_REFUSED, Exchange.Stage.REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_REFUSED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_REFUSED, Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_REFUSED, Exchange.Stage.REFUND_ADDRESS_MISSING),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.SWEEP_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.SWEEP_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_TRIGGERED, Exchange.Stage.SWEEP_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_TRIGGERED, Exchange.Stage.SWEEP_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_FAILED, Exchange.Stage.SWEEP_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_COMPLETED, Exchange.Stage.VENUE_CREDIT_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_CREDIT_TRIGGERED, Exchange.Stage.VENUE_CREDIT_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_CREDIT_TRIGGERED, Exchange.Stage.VENUE_CREDIT_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_CREDIT_FAILED, Exchange.Stage.VENUE_CREDIT_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_CREDIT_COMPLETED, Exchange.Stage.SWEEP_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_POSTING_TRIGGERED, Exchange.Stage.SWEEP_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_POSTING_TRIGGERED, Exchange.Stage.SWEEP_POSTING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_POSTING_FAILED, Exchange.Stage.SWEEP_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_POSTING_COMPLETED, Exchange.Stage.VENUE_ORDER_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_TRIGGERED, Exchange.Stage.VENUE_ORDER_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_TRIGGERED, Exchange.Stage.VENUE_ORDER_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_FAILED, Exchange.Stage.VENUE_ORDER_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_COMPLETED, Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_COMPLETED, Exchange.Stage.VENUE_ORDER_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_COMPLETED, Exchange.Stage.VENUE_ORDER_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED,
        Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED,
        Exchange.Stage.VENUE_ORDER_POSTING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_POSTING_FAILED,
        Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED, Exchange.Stage.VENUE_ORDER_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED, Exchange.Stage.VENUE_ORDER_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_COMPLETED, Exchange.Stage.PAYOUT_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_COMPLETED, Exchange.Stage.PAYOUT_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED, Exchange.Stage.PAYOUT_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED, Exchange.Stage.PAYOUT_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.PAYOUT_TRIGGERED, Exchange.Stage.PAYOUT_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.PAYOUT_TRIGGERED, Exchange.Stage.PAYOUT_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.PAYOUT_FAILED, Exchange.Stage.PAYOUT_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.PAYOUT_COMPLETED, Exchange.Stage.PAYOUT_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.PAYOUT_POSTING_TRIGGERED, Exchange.Stage.PAYOUT_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.PAYOUT_POSTING_TRIGGERED, Exchange.Stage.PAYOUT_POSTING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.PAYOUT_POSTING_FAILED, Exchange.Stage.PAYOUT_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.REFUND_ADDRESS_MISSING),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_ADDRESS_MISSING, Exchange.Stage.REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_ADDRESS_MISSING, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_ADDRESS_MISSING, Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.AWAITING_APPROVAL),
      new StateMachine.Transition<>(Exchange.Stage.AWAITING_APPROVAL, Exchange.Stage.SWEEP_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.AWAITING_APPROVAL, Exchange.Stage.SWEEP_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.AWAITING_APPROVAL, Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.AWAITING_APPROVAL, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.AWAITING_APPROVAL, Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.AWAITING_APPROVAL, Exchange.Stage.REFUND_ADDRESS_MISSING),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_ADDRESS_MISSING, Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED, Exchange.Stage.REFUND_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_TRIGGERED, Exchange.Stage.REFUND_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_TRIGGERED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_FAILED, Exchange.Stage.REFUND_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_COMPLETED, Exchange.Stage.REFUND_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_POSTING_TRIGGERED, Exchange.Stage.REFUND_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_POSTING_TRIGGERED, Exchange.Stage.REFUND_POSTING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_POSTING_FAILED, Exchange.Stage.REFUND_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_ADDRESS_MISSING, Exchange.Stage.HOLDING_MOVE_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_ADDRESS_MISSING, Exchange.Stage.HOLDING_MOVE_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_TRIGGERED, Exchange.Stage.HOLDING_MOVE_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_TRIGGERED, Exchange.Stage.HOLDING_MOVE_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_FAILED, Exchange.Stage.HOLDING_MOVE_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_COMPLETED, Exchange.Stage.HOLDING_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_TRIGGERED, Exchange.Stage.HOLDING_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_TRIGGERED, Exchange.Stage.HOLDING_POSTING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_FAILED, Exchange.Stage.HOLDING_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_COMPLETED, Exchange.Stage.HOLDING_REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_COMPLETED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_COMPLETED, Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_FAILED, Exchange.Stage.HOLDING_REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_FAILED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_FAILED, Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_REFUND_TRIGGERED, Exchange.Stage.REFUND_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_REFUND_TRIGGERED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_CREDIT_FAILED, Exchange.Stage.VENUE_CREDIT_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_POSTING_FAILED, Exchange.Stage.SWEEP_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_FAILED, Exchange.Stage.VENUE_ORDER_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_POSTING_FAILED,
        Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.PAYOUT_FAILED, Exchange.Stage.PAYOUT_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_FAILED, Exchange.Stage.VENUE_RETURN_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_FAILED, Exchange.Stage.VENUE_RETURN_ADDRESS_MISSING),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_FAILED, Exchange.Stage.VENUE_SELL_BACK_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_ADDRESS_MISSING, Exchange.Stage.VENUE_RETURN_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_TRIGGERED, Exchange.Stage.VENUE_RETURN_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_TRIGGERED, Exchange.Stage.VENUE_RETURN_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_FAILED, Exchange.Stage.VENUE_RETURN_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_FAILED, Exchange.Stage.VENUE_RETURN_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_COMPLETED,
        Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED,
        Exchange.Stage.VENUE_RETURN_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED,
        Exchange.Stage.VENUE_RETURN_POSTING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_POSTING_FAILED,
        Exchange.Stage.VENUE_RETURN_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_POSTING_FAILED, Exchange.Stage.DEPOSIT_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_FAILED,
        Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_FAILED, Exchange.Stage.SWEEP_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_FAILED, Exchange.Stage.AWAITING_APPROVAL),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_FAILED, Exchange.Stage.REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_FAILED, Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_FAILED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_FAILED, Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_FAILED, Exchange.Stage.REFUND_ADDRESS_MISSING),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_FAILED, Exchange.Stage.HOLDING_MOVE_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_FAILED, Exchange.Stage.REFUND_ADDRESS_MISSING),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_FAILED, Exchange.Stage.REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_FAILED, Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_FAILED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_FAILED, Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_POSTING_FAILED, Exchange.Stage.REFUND_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_FAILED, Exchange.Stage.REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_FAILED, Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_FAILED, Exchange.Stage.HOLDING_REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_FAILED, Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_FAILED, Exchange.Stage.REFUND_ADDRESS_MISSING),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_FAILED, Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_FAILED, Exchange.Stage.SWEEP_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_RELEASED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_REFUSED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.SWEEP_FAILED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.AWAITING_APPROVAL,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_ADDRESS_MISSING,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_FAILED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_COMPLETED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.HOLDING_POSTING_FAILED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_FAILED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_TRIGGERED,
        Exchange.Stage.REFUND_SCREENING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_TRIGGERED,
        Exchange.Stage.REFUND_SCREENING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_TRIGGERED,
        Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_FAILED,
        Exchange.Stage.REFUND_SCREENING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_FAILED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_FAILED,
        Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_COMPLETED,
        Exchange.Stage.REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_COMPLETED,
        Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_COMPLETED,
        Exchange.Stage.HOLDING_REFUND_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_COMPLETED,
        Exchange.Stage.REFUND_UNAVAILABLE),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_COMPLETED,
        Exchange.Stage.REFUND_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_FAILED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_ADDRESS_MISSING,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_FAILED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.REFUND_SCREENING_COMPLETED,
        Exchange.Stage.VENUE_RETURN_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.PAYOUT_FAILED,
        Exchange.Stage.VENUE_SELL_BACK_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.PAYOUT_FAILED,
        Exchange.Stage.VENUE_RETURN_ADDRESS_MISSING),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_ADDRESS_MISSING,
        Exchange.Stage.VENUE_SELL_BACK_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_TRIGGERED,
        Exchange.Stage.VENUE_SELL_BACK_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_TRIGGERED,
        Exchange.Stage.VENUE_SELL_BACK_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_FAILED,
        Exchange.Stage.VENUE_SELL_BACK_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_FAILED,
        Exchange.Stage.VENUE_SELL_BACK_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_COMPLETED,
        Exchange.Stage.VENUE_SELL_BACK_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_COMPLETED,
        Exchange.Stage.VENUE_SELL_BACK_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_POSTING_TRIGGERED,
        Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_POSTING_TRIGGERED,
        Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED,
        Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED,
        Exchange.Stage.VENUE_SELL_BACK_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED,
        Exchange.Stage.VENUE_SELL_BACK_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED,
        Exchange.Stage.VENUE_RETURN_SHORTFALL_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED,
        Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_SHORTFALL_TRIGGERED,
        Exchange.Stage.VENUE_RETURN_SHORTFALL_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_SHORTFALL_TRIGGERED,
        Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED,
        Exchange.Stage.VENUE_RETURN_SHORTFALL_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_SHORTFALL_COMPLETED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED,
        Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED,
        Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED,
        Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_COMPLETED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED,
        Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_COMPLETED,
        Exchange.Stage.REFUND_SCREENING_TRIGGERED),
      new StateMachine.Transition<>(Exchange.Stage.AWAITING_DEPOSIT, Exchange.Stage.EXPIRED),
      new StateMachine.Transition<>(Exchange.Stage.EXPIRED, Exchange.Stage.DEPOSIT_CONFIRMING));

    @Test
    void shouldListExactlyTheAllowedStageChanges() {
      // when
      var actual = Exchange.STATE_MACHINE.transitions();

      // then
      assertThat(actual).isEqualTo(LISTED);
    }

    @Test
    void shouldRefuseEveryStageChangeNotListed() {
      // given
      var notListed = new ArrayList<StateMachine.Transition<Exchange.Stage>>();
      for (var from : Exchange.Stage.values()) {
        for (var to : Exchange.Stage.values()) {
          var transition = new StateMachine.Transition<>(from, to);
          if (!LISTED.contains(transition)) {
            notListed.add(transition);
          }
        }
      }

      // when
      var refused = notListed.stream().filter(transition -> refuses(inStage(transition.from()), transition.to()))
        .toList();

      // then
      assertThat(refused).isEqualTo(notListed);
    }

    @Test
    void shouldPublishTheStatusWhenAStageChangeMovesItAndTheRequestsOfTheTriggers() {
      // given
      var expected = new HashMap<StateMachine.Transition<Exchange.Stage>, @Nullable StateChangedEvent>();
      LISTED.forEach(transition -> {
        var changed = inStage(transition.to());
        expected.put(transition, transition.from().status() == transition.to().status()
          ? null
          : new ExchangeStatusChanged(changed.publicId(), changed.status(),
            changed.stageHistory().getLast().changedAt().toInstant()));
      });
      expected.put(
        new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_CONFIRMED, Exchange.Stage.DEPOSIT_POSTING_TRIGGERED),
        new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC)));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_POSTING_COMPLETED,
        Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED),
        new DepositScreeningRequested(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, SOME_DEPOSIT_ADDRESS,
          SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC)));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.SWEEP_COMPLETED, Exchange.Stage.VENUE_CREDIT_TRIGGERED),
        new VenueCreditRequested(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE, Asset.BTC, SOME_SWEEP_HASH));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.VENUE_CREDIT_COMPLETED,
        Exchange.Stage.SWEEP_POSTING_TRIGGERED),
        new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, SOME_SWEPT_AMOUNT, SOME_SWEEP_FEE));
      var firstOrder = new VenueOrderRequested(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, SOME_SWEPT_AMOUNT, Asset.ETH);
      List.of(Exchange.Stage.SWEEP_POSTING_COMPLETED, Exchange.Stage.VENUE_ORDER_COMPLETED,
        Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED).forEach(
          from -> expected.put(
            new StateMachine.Transition<>(from, Exchange.Stage.VENUE_ORDER_TRIGGERED), firstOrder));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_COMPLETED,
        Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED),
        new VenueOrderPostingRequested(SOME_EXCHANGE_ID, FIRST_ORDER_POSTING_REFERENCE, 1, btc("0.3"), eth("4.8"),
          eth("0.0048"), btc("0.01")));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.PAYOUT_COMPLETED,
        Exchange.Stage.PAYOUT_POSTING_TRIGGERED),
        new PayoutPostingRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_POSTING_REFERENCE, SOME_PAID_OUT, SOME_PAYOUT_FEE,
          SOME_PAYOUT_VENUE_FEES, SOME_PAYOUT_MARGIN));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.REFUND_COMPLETED,
        Exchange.Stage.REFUND_POSTING_TRIGGERED),
        new RefundPostingRequested(SOME_EXCHANGE_ID, SOME_REFUND_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC),
          SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_NETWORK_FEE));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.HOLDING_MOVE_COMPLETED,
        Exchange.Stage.HOLDING_POSTING_TRIGGERED),
        new HoldingPostingRequested(SOME_EXCHANGE_ID, SOME_HOLDING_POSTING_REFERENCE, SOME_MOVED_AMOUNT,
          SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_NETWORK_FEE));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_POSTING_FAILED,
        Exchange.Stage.DEPOSIT_POSTING_TRIGGERED),
        new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC)));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.DEPOSIT_SCREENING_FAILED,
        Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED),
        new DepositScreeningRequested(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, SOME_DEPOSIT_ADDRESS,
          SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC)));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.REFUND_POSTING_FAILED,
        Exchange.Stage.REFUND_POSTING_TRIGGERED),
        new RefundPostingRequested(SOME_EXCHANGE_ID, SOME_REFUND_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC),
          SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_NETWORK_FEE));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.VENUE_CREDIT_FAILED,
        Exchange.Stage.VENUE_CREDIT_TRIGGERED),
        new VenueCreditRequested(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE, Asset.BTC, SOME_SWEEP_HASH));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.SWEEP_POSTING_FAILED,
        Exchange.Stage.SWEEP_POSTING_TRIGGERED),
        new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, SOME_SWEPT_AMOUNT, SOME_SWEEP_FEE));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_FAILED,
        Exchange.Stage.VENUE_ORDER_TRIGGERED), firstOrder);
      expected.put(new StateMachine.Transition<>(Exchange.Stage.VENUE_ORDER_POSTING_FAILED,
        Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED),
        new VenueOrderPostingRequested(SOME_EXCHANGE_ID, FIRST_ORDER_POSTING_REFERENCE, 1, btc("0.3"), eth("4.8"),
          eth("0.0048"), btc("0.01")));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.VENUE_RETURN_COMPLETED,
        Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED),
        new VenueReturnPostingRequested(SOME_EXCHANGE_ID, venueReturnPostingReference(SOME_EXCHANGE_ID),
          SOME_RETURNED, SOME_RETURN_FEE,
          SOME_RETURN_LEFTOVER));
      expected.put(new StateMachine.Transition<>(Exchange.Stage.VENUE_SELL_BACK_FAILED,
        Exchange.Stage.VENUE_SELL_BACK_TRIGGERED),
        new VenueOrderRequested(SOME_EXCHANGE_ID, SECOND_ORDER_REFERENCE, SOME_SELL_BACK_AMOUNT, Asset.BTC));
      var sellBackPosting = new SellBackPostingRequested(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE, 2,
        SOME_SELL_BACK_AMOUNT, btc("0.49"), btc("0.0005"), eth("0"), SOME_PAYOUT_VENUE_FEES);
      List.of(Exchange.Stage.VENUE_SELL_BACK_COMPLETED, Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED).forEach(
        from -> expected.put(new StateMachine.Transition<>(from, Exchange.Stage.VENUE_SELL_BACK_POSTING_TRIGGERED),
          sellBackPosting));
      var shortfall = new WriteOffDue(SOME_EXCHANGE_ID, new RecordWriteOff(shortfallOrigin(SOME_EXCHANGE_ID),
        SOME_EXCHANGE_ID, null, SOME_SHORTFALL, LedgerAccount.OWED_TO_GUESTS, SHORTFALL_REASON));
      List.of(Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED, Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED).forEach(
        from -> expected.put(new StateMachine.Transition<>(from, Exchange.Stage.VENUE_RETURN_SHORTFALL_TRIGGERED),
          shortfall));
      var surplus = new VenueReturnSurplusPostingRequested(SOME_EXCHANGE_ID,
        surplusPostingReference(SOME_EXCHANGE_ID), SOME_SURPLUS);
      List.of(Exchange.Stage.VENUE_SELL_BACK_POSTING_COMPLETED, Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED)
        .forEach(from -> expected.put(
          new StateMachine.Transition<>(from, Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED), surplus));

      // when
      var actual = new HashMap<StateMachine.Transition<Exchange.Stage>, @Nullable StateChangedEvent>();
      LISTED.forEach(transition -> actual.put(transition,
        Exchange.STATE_MACHINE.getTransitionAction(inStage(transition.from()), transition.to())
          .apply(inStage(transition.to()))));

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldSayWhichChangeWasRefused() {
      // given
      var exchange = createdExchange();

      // when / then
      assertThatThrownBy(() -> Exchange.STATE_MACHINE.getTransitionAction(exchange, Exchange.Stage.AWAITING_DEPOSIT))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange %s cannot move from AWAITING_DEPOSIT to AWAITING_DEPOSIT".formatted(SOME_EXCHANGE_ID));
    }

    static Exchange inStage(Exchange.Stage stage) {
      return switch (stage) {
        case AWAITING_DEPOSIT -> createdExchange();
        case DEPOSIT_CONFIRMING -> confirmingExchange();
        case DEPOSIT_CONFIRMED -> confirmedExchange();
        case DEPOSIT_POSTING_TRIGGERED -> postingExchange();
        case DEPOSIT_POSTING_COMPLETED -> postedExchange();
        case DEPOSIT_POSTING_FAILED -> postingFailedExchange();
        case DEPOSIT_SCREENING_TRIGGERED -> screeningExchange();
        case DEPOSIT_SCREENING_COMPLETED -> screenedExchange();
        case DEPOSIT_SCREENING_FAILED -> screeningFailedExchange();
        case DEPOSIT_HELD -> heldExchange();
        case DEPOSIT_RELEASED -> reviewReleasedExchange();
        case DEPOSIT_REFUSED -> reviewRefusedExchange();
        case SWEEP_TRIGGERED -> sweepingExchange();
        case SWEEP_COMPLETED -> sweptExchange();
        case SWEEP_FAILED -> sweepTimedOutExchange();
        case VENUE_CREDIT_TRIGGERED -> creditingExchange();
        case VENUE_CREDIT_COMPLETED -> creditedExchange();
        case VENUE_CREDIT_FAILED -> creditFailedExchange();
        case SWEEP_POSTING_TRIGGERED -> sweepPostingExchange();
        case SWEEP_POSTING_COMPLETED -> sweepPostedExchange();
        case SWEEP_POSTING_FAILED -> sweepPostingFailedExchange();
        case VENUE_ORDER_TRIGGERED -> firstOrderingExchange();
        case VENUE_ORDER_COMPLETED -> firstOrderSettledExchange(PART_FILLED_ORDER);
        case VENUE_ORDER_FAILED -> firstOrderTimedOutExchange();
        case VENUE_ORDER_POSTING_TRIGGERED -> firstOrderPostingExchange();
        case VENUE_ORDER_POSTING_COMPLETED -> firstOrderPostedExchange();
        case VENUE_ORDER_POSTING_FAILED -> firstOrderPostingFailedExchange();
        case PAYOUT_TRIGGERED -> payingOutExchange();
        case PAYOUT_COMPLETED -> paidOutExchange();
        case PAYOUT_FAILED -> payoutTimedOutExchange();
        case PAYOUT_POSTING_TRIGGERED -> payoutPostingExchange();
        case PAYOUT_POSTING_COMPLETED -> payoutPostedExchange();
        case PAYOUT_POSTING_FAILED -> payoutPostingFailedExchange();
        case REFUND_TRIGGERED -> refundingExchange();
        case REFUND_COMPLETED -> refundedExchange();
        case REFUND_FAILED -> refundTimedOutExchange();
        case REFUND_POSTING_TRIGGERED -> refundPostingExchange();
        case REFUND_POSTING_COMPLETED -> refundPostedExchange();
        case REFUND_POSTING_FAILED -> refundPostingFailedExchange();
        case REFUND_UNAVAILABLE -> refundUnavailableExchange();
        case REFUND_ADDRESS_MISSING -> refundAddressMissingExchange();
        case AWAITING_APPROVAL -> awaitingApprovalExchange();
        case UNAPPROVED_REFUND_TRIGGERED -> unapprovedRefundingExchange();
        case HOLDING_MOVE_TRIGGERED -> holdingMovingExchange();
        case HOLDING_MOVE_COMPLETED -> holdingMovedExchange();
        case HOLDING_MOVE_FAILED -> holdingMoveTimedOutExchange();
        case HOLDING_POSTING_TRIGGERED -> holdingPostingExchange();
        case HOLDING_POSTING_COMPLETED -> holdingPostedExchange();
        case HOLDING_POSTING_FAILED -> holdingPostingFailedExchange();
        case HOLDING_REFUND_TRIGGERED -> holdingRefundingExchange();
        case VENUE_RETURN_ADDRESS_MISSING -> returnAddressMissingExchange();
        case VENUE_RETURN_TRIGGERED -> returningExchange();
        case VENUE_RETURN_COMPLETED -> returnSettledExchange(COMPLETED_RETURN);
        case VENUE_RETURN_FAILED -> returnTimedOutExchange();
        case VENUE_RETURN_POSTING_TRIGGERED -> returnPostingExchange(COMPLETED_RETURN);
        case VENUE_RETURN_POSTING_COMPLETED -> returnPostedExchange();
        case VENUE_RETURN_POSTING_FAILED -> returnPostingFailedExchange();
        case REFUND_SCREENING_TRIGGERED -> refundScreeningExchange();
        case REFUND_SCREENING_COMPLETED -> refundScreeningCompletedExchange();
        case REFUND_SCREENING_FAILED -> refundScreeningStoppedExchange();
        case VENUE_SELL_BACK_TRIGGERED -> sellingBackExchange();
        case VENUE_SELL_BACK_COMPLETED -> sellBackSettledExchange(SHORT_SELL_BACK);
        case VENUE_SELL_BACK_FAILED -> sellBackTimedOutExchange();
        case VENUE_SELL_BACK_POSTING_TRIGGERED -> sellBackPostingExchange(SHORT_SELL_BACK);
        case VENUE_SELL_BACK_POSTING_COMPLETED -> sellBackPostedExchange(SHORT_SELL_BACK);
        case VENUE_SELL_BACK_POSTING_FAILED -> sellBackPostingFailedExchange();
        case VENUE_RETURN_SHORTFALL_TRIGGERED -> shortfallPendingExchange();
        case VENUE_RETURN_SHORTFALL_COMPLETED -> shortfallSettledExchange(true);
        case VENUE_RETURN_SHORTFALL_FAILED -> shortfallSettledExchange(false);
        case VENUE_RETURN_SURPLUS_POSTING_TRIGGERED -> surplusPostingExchange();
        case VENUE_RETURN_SURPLUS_POSTING_COMPLETED -> surplusPostedExchange();
        case VENUE_RETURN_SURPLUS_POSTING_FAILED -> surplusPostingFailedExchange();
        case EXPIRED -> expiredExchange();
      };
    }

    private static boolean refuses(Exchange exchange, Exchange.Stage target) {
      try {
        Exchange.STATE_MACHINE.getTransitionAction(exchange, target);
        return false;
      } catch (ExchangeStateMachineException e) {
        return true;
      }
    }
  }

  @Nested
  class WhenDepositSeen {

    @Test
    void shouldRecordTheFirstDepositAndMoveToConfirming() {
      // given
      var created = createdExchange();
      var confirming = created.toBuilder()
        .deposit(new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 0, 2))
        .creationIpKey(null)
        .stageHistory(List.of(created.stageHistory().getFirst(),
          StageHistory.newStage(Exchange.Stage.DEPOSIT_CONFIRMING, SOME_DEPOSIT_TIME)))
        .build();
      var expected = List.of(new ExchangeChangeResult(confirming,
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.CONFIRMING, SOME_DEPOSIT_TIME)));

      // when
      var actual = depositSeen(created, seenDeposit(0), REQUIRED_CONFIRMATIONS);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldConfirmAFirstDepositThatAlreadyHasItsConfirmations() {
      // given
      var created = createdExchange();
      var confirming = created.toBuilder()
        .deposit(new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 3, 2))
        .creationIpKey(null)
        .stageHistory(List.of(created.stageHistory().getFirst(),
          StageHistory.newStage(Exchange.Stage.DEPOSIT_CONFIRMING, SOME_DEPOSIT_TIME)))
        .build();
      var confirmed = confirming.toBuilder()
        .stageHistory(List.of(created.stageHistory().getFirst(),
          StageHistory.newStage(Exchange.Stage.DEPOSIT_CONFIRMING, SOME_DEPOSIT_TIME),
          StageHistory.newStage(Exchange.Stage.DEPOSIT_CONFIRMED, SOME_DEPOSIT_TIME)))
        .build();
      var expected = List.of(
        new ExchangeChangeResult(confirming,
          new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.CONFIRMING, SOME_DEPOSIT_TIME)),
        new ExchangeChangeResult(confirmed, null));

      // when
      var actual = depositSeen(created, seenDeposit(3), REQUIRED_CONFIRMATIONS);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRaiseTheConfirmationsWithoutAStageChangeBelowTheCount() {
      // given
      var fiveForBtc = new RequiredConfirmations(Map.of(Asset.BTC, 5, Asset.ETH, 12, Asset.USDT, 12, Asset.USDC, 12));
      var confirming = depositSeen(createdExchange(), seenDeposit(1), fiveForBtc).getLast()
        .exchange();
      var expected = List.of(new ExchangeChangeResult(confirming.toBuilder()
        .deposit(new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 3, 5))
        .build(), null));

      // when
      var actual = depositSeen(confirming, seenDeposit(3), fiveForBtc);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldConfirmTheDepositWhenItsConfirmationsReachTheCount() {
      // given
      var confirming = confirmingExchange();
      var raised = confirming.toBuilder()
        .deposit(new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 2, 2))
        .build();
      var history = new ArrayList<>(confirming.stageHistory());
      history.add(StageHistory.newStage(Exchange.Stage.DEPOSIT_CONFIRMED, SOME_DEPOSIT_TIME));
      var expected = List.of(new ExchangeChangeResult(raised, null),
        new ExchangeChangeResult(raised.toBuilder().stageHistory(List.copyOf(history)).build(), null));

      // when
      var actual = depositSeen(confirming, seenDeposit(2), REQUIRED_CONFIRMATIONS);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldKeepTheCountRecordedAtFirstSight() {
      // given
      var confirming = confirmingExchange();
      var twentyForBtc = new RequiredConfirmations(
        Map.of(Asset.BTC, 20, Asset.ETH, 12, Asset.USDT, 12, Asset.USDC, 12));

      // when
      var actual = depositSeen(confirming, seenDeposit(2), twentyForBtc).getLast().exchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.DEPOSIT_CONFIRMED);
    }

    @Test
    void shouldRecordTheAmountReceivedWhenItDiffersFromTheAmountToSend() {
      // given
      var seen = new SeenDeposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.4", Asset.BTC), 0);
      var expected = new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.4", Asset.BTC), 0, 2);

      // when
      var actual = depositSeen(createdExchange(), seen, REQUIRED_CONFIRMATIONS).getLast()
        .exchange().deposit();

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void shouldChangeNothingForConfirmationsNotAboveThoseRecorded(int confirmations) {
      // when
      var actual = depositSeen(confirmingExchange(), seenDeposit(confirmations), REQUIRED_CONFIRMATIONS);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldChangeNothingOnceTheDepositIsConfirmed() {
      // when
      var actual = depositSeen(confirmedExchange(), seenDeposit(3), REQUIRED_CONFIRMATIONS);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldOpenAnExtraDepositForADepositInAnotherAsset() {
      // given
      var exchange = createdExchange();
      var seen = wrongAssetSeen(0);
      var opened = exchange.toBuilder().extraDeposits(List.of(firstSeenBy(exchange, seen))).build();
      var expected = List.of(
        new ExchangeChangeResult(opened, new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID)),
        new ExchangeChangeResult(opened, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.VERIFYING,
          SOME_DEPOSIT_TIME)));

      // when
      var actual = depositSeen(exchange, seen, REQUIRED_CONFIRMATIONS);

      // then
      assertThat(actual).isEqualTo(expected);
      assertThat(opened.verifyingReason()).isEqualTo(VerifyingReason.IRREGULAR_DEPOSIT);
    }

    @Test
    void shouldRefuseToConfirmADepositWithoutItsConfirmations() {
      // given
      var confirming = confirmingExchange();

      // when / then
      assertThatThrownBy(() -> confirming.confirmDeposit(SOME_DEPOSIT_CLOCK))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no deposit with its confirmations".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefuseToRaiseTheConfirmationsWithoutADeposit() {
      // given
      var created = createdExchange();

      // when / then
      assertThatThrownBy(() -> created.raiseConfirmations(seenDeposit(1)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no deposit".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldKeepAnotherTransferAsACandidateWhileTheDepositConfirms() {
      // given
      var confirming = confirmingExchange();
      var seen = new SeenDeposit(OTHER_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 2);
      var expected = List.of(new ExchangeChangeResult(confirming.toBuilder().depositCandidates(List.of(seen)).build(),
        null));

      // when
      var actual = depositSeen(confirming, seen, REQUIRED_CONFIRMATIONS);

      // then
      assertThat(actual).isEqualTo(expected);
    }
  }

  @Nested
  class WhenPosting {

    @Test
    void shouldRequestThePostingOfTheConfirmedDeposit() {
      // given
      var confirmed = confirmedExchange();
      var expected = new ExchangeChangeResult(withStages(confirmed, Exchange.Stage.DEPOSIT_POSTING_TRIGGERED),
        new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC)));

      // when
      var actual = confirmed.requestPosting(SOME_POSTING_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseToRequestThePostingWithoutAConfirmedDeposit() {
      // given
      var withoutDeposit = confirmedExchange().toBuilder().deposit(null).build();

      // when / then
      assertThatThrownBy(() -> withoutDeposit.requestPosting(SOME_POSTING_CLOCK))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no deposit with its confirmations".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldCompleteThePostingWithinConfirmingWhenPosted() {
      // given
      var posting = postingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(posting, Exchange.Stage.DEPOSIT_POSTING_COMPLETED),
        null));

      // when
      var actual = posted(posting, PostingOutcome.POSTED);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFailThePostingWithinConfirmingAndRecordTheRefusedReferenceWhenRefused() {
      // given
      var posting = postingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(posting.toBuilder()
        .refusedPostings(List.of(SOME_POSTING_REFERENCE)).build(), Exchange.Stage.DEPOSIT_POSTING_FAILED), null));

      // when
      var actual = posted(posting, PostingOutcome.REFUSED);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldCompleteThePostingWhenPostedAfterTheTimeout() {
      // given
      var failed = postingFailedExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(failed, Exchange.Stage.DEPOSIT_POSTING_COMPLETED),
        null));

      // when
      var actual = posted(failed, PostingOutcome.POSTED);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRecordALateRefusalWithNoStageChange() {
      // given
      var timedOut = postingFailedExchange();
      var expected = List.of(new ExchangeChangeResult(timedOut.toBuilder()
        .refusedPostings(List.of(SOME_POSTING_REFERENCE)).build(), null));

      // when
      var actual = posted(timedOut, PostingOutcome.REFUSED);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldPostUnderTheSecondReferenceOnceTheFirstWasRefused() {
      // given
      var refused = posted(postingExchange(), PostingOutcome.REFUSED).getLast().exchange();

      // when
      var actual = refused.depositPostingReference();

      // then
      assertThat(actual).isEqualTo(SOME_POSTING_REFERENCE + ":2");
    }

    @Test
    void shouldIgnoreARefusalOfAnOlderReference() {
      // given
      var refused = posted(postingExchange(), PostingOutcome.REFUSED).getLast().exchange();

      // when
      var actual = refused.postingSteps(SOME_POSTING_REFERENCE, PostingOutcome.REFUSED, SOME_POSTING_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"DEPOSIT_POSTING_TRIGGERED",
      "DEPOSIT_POSTING_FAILED"}, mode = EnumSource.Mode.EXCLUDE)
    void shouldTakeNoStepForAResultOutsideThePostingStep(Exchange.Stage stage) {
      // when
      var actual = Arrays.stream(PostingOutcome.values())
        .flatMap(outcome -> TransitionTests.inStage(stage).postingSteps(outcome, SOME_POSTING_CLOCK).stream())
        .toList();

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldFailThePostingWithinConfirmingWhenNoResultCameInTime() {
      // given
      var posting = postingExchange();
      var expected = new ExchangeChangeResult(withStages(posting, Exchange.Stage.DEPOSIT_POSTING_FAILED), null);

      // when
      var actual = posting.failPosting(SOME_POSTING_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldAwaitThePostingOnlyWhenRequestedOrFailed(Exchange.Stage stage) {
      // when
      var actual = TransitionTests.inStage(stage).awaitsPosting();

      // then
      assertThat(actual).isEqualTo(stage == Exchange.Stage.DEPOSIT_POSTING_TRIGGERED
        || stage == Exchange.Stage.DEPOSIT_POSTING_FAILED);
    }

    @Test
    void shouldDeriveTheReferenceFromTheExchangeIdAndTheStage() {
      // when
      var actual = createdExchange().referenceOf(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED);

      // then
      assertThat(actual).isEqualTo(SOME_POSTING_REFERENCE);
    }

    private static Exchange withStages(Exchange exchange, Exchange.Stage... stages) {
      var history = new ArrayList<>(exchange.stageHistory());
      for (var stage : stages) {
        history.add(StageHistory.newStage(stage, SOME_POSTING_TIME));
      }
      return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
    }
  }

  @Nested
  class WhenScreening {

    @Test
    void shouldRequestTheScreeningOfTheRecordedDeposit() {
      // given
      var recorded = postedExchange();
      var history = new ArrayList<>(recorded.stageHistory());
      history.add(StageHistory.newStage(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED, SOME_SCREENING_TIME));
      var expected = new ExchangeChangeResult(recorded.toBuilder().stageHistory(List.copyOf(history)).build(),
        new DepositScreeningRequested(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, SOME_DEPOSIT_ADDRESS,
          SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC)));

      // when
      var actual = recorded.requestScreening(SOME_SCREENING_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseToRequestScreeningWithoutAConfirmedDeposit() {
      // given
      var withoutDeposit = postedExchange().toBuilder().deposit(null).build();

      // when / then
      assertThatThrownBy(() -> withoutDeposit.requestScreening(SOME_SCREENING_CLOCK))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no deposit with its confirmations".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldCompleteScreeningOnProceedWithinConfirming() {
      // given
      var screening = screeningExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(screening, Exchange.Stage.DEPOSIT_SCREENING_COMPLETED),
        null));

      // when
      var actual = screened(screening, ScreeningDecision.PROCEED);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
    void shouldCompleteScreeningAndHoldTheDepositInVerifying(ScreeningDecision decision) {
      // given
      var screening = screeningExchange();
      var expected = List.of(
        new ExchangeChangeResult(withStages(screening, Exchange.Stage.DEPOSIT_SCREENING_COMPLETED), null),
        new ExchangeChangeResult(
          withStages(screening, Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.DEPOSIT_HELD),
          new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.VERIFYING, SOME_SCREENING_TIME)));

      // when
      var actual = screened(screening, decision);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldApplyADecisionThatArrivesAfterTheTimeout() {
      // given
      var failed = screeningFailedExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(failed, Exchange.Stage.DEPOSIT_SCREENING_COMPLETED),
        null));

      // when
      var actual = screened(failed, ScreeningDecision.PROCEED);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"DEPOSIT_SCREENING_TRIGGERED",
      "DEPOSIT_SCREENING_FAILED"}, mode = EnumSource.Mode.EXCLUDE)
    void shouldTakeNoStepForADecisionOutsideTheScreeningStep(Exchange.Stage stage) {
      // when
      var actual = TransitionTests.inStage(stage).screeningSteps(ScreeningDecision.HOLD, SOME_SCREENING_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldFailScreeningWithinConfirmingWhenNoDecisionCameInTime() {
      // given
      var screening = screeningExchange();
      var expected = new ExchangeChangeResult(withStages(screening, Exchange.Stage.DEPOSIT_SCREENING_FAILED), null);

      // when
      var actual = screening.failScreening(SOME_SCREENING_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldAwaitScreeningOnlyWhenRequestedOrTimedOut(Exchange.Stage stage) {
      // when
      var actual = TransitionTests.inStage(stage).awaitsScreening();

      // then
      assertThat(actual).isEqualTo(stage == Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED
        || stage == Exchange.Stage.DEPOSIT_SCREENING_FAILED);
    }

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldBeDelayedOnlyWhileWaitingForAnOperator(Exchange.Stage stage) {
      // when
      var actual = TransitionTests.inStage(stage).isDelayed();

      // then
      assertThat(actual).isEqualTo(Set
        .of(Exchange.Stage.DEPOSIT_POSTING_FAILED, Exchange.Stage.DEPOSIT_SCREENING_FAILED,
          Exchange.Stage.SWEEP_FAILED, Exchange.Stage.VENUE_CREDIT_FAILED, Exchange.Stage.SWEEP_POSTING_FAILED,
          Exchange.Stage.VENUE_ORDER_FAILED, Exchange.Stage.VENUE_ORDER_POSTING_FAILED,
          Exchange.Stage.PAYOUT_FAILED, Exchange.Stage.REFUND_FAILED, Exchange.Stage.HOLDING_MOVE_FAILED,
          Exchange.Stage.VENUE_RETURN_FAILED, Exchange.Stage.REFUND_SCREENING_FAILED,
          Exchange.Stage.VENUE_SELL_BACK_FAILED, Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED,
          Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED, Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED)
        .contains(stage));
    }

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldGiveAVerifyingReasonOnlyWhileTheDepositIsHeldOrItsReviewDecided(Exchange.Stage stage) {
      // given
      var held = Set.of(Exchange.Stage.DEPOSIT_HELD, Exchange.Stage.DEPOSIT_RELEASED, Exchange.Stage.DEPOSIT_REFUSED);

      // when
      var actual = TransitionTests.inStage(stage).verifyingReason();

      // then
      assertThat(actual).isEqualTo(held.contains(stage) ? VerifyingReason.DEPOSIT_SCREENING : null);
    }

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldKnowTheStagesAHeldExchangeHasBeenIn(Exchange.Stage stage) {
      // when
      var actual = heldExchange().hasBeen(stage);

      // then
      assertThat(actual).isEqualTo(Set.of(Exchange.Stage.AWAITING_DEPOSIT, Exchange.Stage.DEPOSIT_CONFIRMING,
        Exchange.Stage.DEPOSIT_CONFIRMED, Exchange.Stage.DEPOSIT_POSTING_TRIGGERED,
        Exchange.Stage.DEPOSIT_POSTING_COMPLETED, Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED,
        Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.DEPOSIT_HELD).contains(stage));
    }

    @Test
    void shouldDeriveAReferenceFromTheExchangeIdAndTheStage() {
      // when
      var actual = createdExchange().referenceOf(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED);

      // then
      assertThat(actual).isEqualTo(SOME_SCREENING_REFERENCE);
    }

    private static Exchange withStages(Exchange exchange, Exchange.Stage... stages) {
      var history = new ArrayList<>(exchange.stageHistory());
      for (var stage : stages) {
        history.add(StageHistory.newStage(stage, SOME_SCREENING_TIME));
      }
      return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
    }
  }

  @Nested
  class WhenReviewing {

    @ParameterizedTest
    @EnumSource(ReviewOutcome.class)
    void shouldMoveAHeldExchangeToTheStageOfTheDecisionAndSignalIt(ReviewOutcome outcome) {
      // given
      var held = heldExchange();
      var order = reviewOrder(outcome);
      var history = new ArrayList<>(held.stageHistory());
      history.add(StageHistory.newStage(outcome.stage(), SOME_REVIEW_TIME));
      var expected = new ExchangeChangeResult(held.toBuilder()
        .review(new Review(SOME_REVIEW_KEY, outcome, SOME_REVIEW_REASON, SOME_REVIEW_TIME))
        .stageHistory(List.copyOf(history))
        .build(), new ReviewDecided(SOME_EXCHANGE_ID));

      // when
      var actual = held.decideReview(order, SOME_REVIEW_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldKeepTheReviewStageOfEachOutcome() {
      // given
      var expected = Map.of(ReviewOutcome.RELEASE, Exchange.Stage.DEPOSIT_RELEASED, ReviewOutcome.REFUND,
        Exchange.Stage.DEPOSIT_REFUSED);

      // when
      var actual = Map.of(ReviewOutcome.RELEASE, ReviewOutcome.RELEASE.stage(), ReviewOutcome.REFUND,
        ReviewOutcome.REFUND.stage());

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = "DEPOSIT_HELD", mode = EnumSource.Mode.EXCLUDE)
    void shouldRefuseADecisionOutsideTheHold(Exchange.Stage stage) {
      // given
      var exchange = TransitionTests.inStage(stage);

      // when / then
      assertThatThrownBy(() -> exchange.decideReview(SOME_RELEASE_ORDER, SOME_REVIEW_CLOCK))
        .isInstanceOf(ReviewNotOpenException.class)
        .hasMessage("Exchange %s is not held for a review".formatted(exchange.publicId()));
    }

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldAwaitAReviewOnlyWhileHeld(Exchange.Stage stage) {
      // when
      var actual = TransitionTests.inStage(stage).awaitsReview();

      // then
      assertThat(actual).isEqualTo(stage == Exchange.Stage.DEPOSIT_HELD);
    }

    @Test
    void shouldKnowADecisionRepeatedWithItsKey() {
      // given
      var released = reviewReleasedExchange();

      // when
      var actual = released.reviewDecidedWith(SOME_RELEASE_ORDER);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldRefuseTheKeyOfADecisionGivenAnotherReason() {
      // given
      var released = reviewReleasedExchange();

      // when / then
      assertThatThrownBy(
        () -> released.reviewDecidedWith(new ReviewOrder(SOME_REVIEW_KEY, ReviewOutcome.RELEASE, "Another reason")))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key review-1 was already used for a different review decision");
    }

    @Test
    void shouldNotTakeAnotherKeyForARepeat() {
      // given
      var released = reviewReleasedExchange();

      // when
      var actual = released.reviewDecidedWith(new ReviewOrder("review-2", ReviewOutcome.RELEASE, SOME_REVIEW_REASON));

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldNotTakeAnyDecisionForARepeatBeforeOneIsMade() {
      // when
      var actual = heldExchange().reviewDecidedWith(SOME_RELEASE_ORDER);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldRefuseTheKeyOfADecisionForTheOtherOutcome() {
      // given
      var released = reviewReleasedExchange();

      // when / then
      assertThatThrownBy(() -> released.reviewDecidedWith(SOME_REFUND_ORDER))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key review-1 was already used for a different review decision");
    }

    @Test
    void shouldGiveTheOutcomeDecided() {
      // given
      var expected = Map.of(ReviewOutcome.RELEASE, ReviewOutcome.RELEASE, ReviewOutcome.REFUND, ReviewOutcome.REFUND);

      // when
      var actual = Map.of(ReviewOutcome.RELEASE, reviewReleasedExchange().reviewOutcome(), ReviewOutcome.REFUND,
        reviewRefusedExchange().reviewOutcome());

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldRefuseToGiveAnOutcomeBeforeADecision() {
      // given
      var held = heldExchange();

      // when / then
      assertThatThrownBy(held::reviewOutcome)
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no review decision".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefundAReviewRefusalFromTheStageOfAnOutsideLimitsRefund() {
      // when
      var actual = RefundReason.REVIEW_REFUSED.refundStage();

      // then
      assertThat(actual).isEqualTo(Exchange.Stage.REFUND_TRIGGERED);
    }

    @Test
    void shouldRefundAFailedExchangeFromCustodyFromTheStageOfAnOutsideLimitsRefund() {
      // when
      var actual = RefundReason.EXCHANGE_FAILED.refundStage();

      // then
      assertThat(actual).isEqualTo(Exchange.Stage.REFUND_TRIGGERED);
    }
  }

  @Nested
  class WhenSweeping {

    @Test
    void shouldEnterExchangingThenRecordTheSweepAndRequestIt() {
      // given
      var screened = screenedExchange();
      var triggered = withStages(screened, Exchange.Stage.SWEEP_TRIGGERED);
      var expected = List.of(
        new ExchangeChangeResult(triggered,
          new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.EXCHANGING, SOME_SWEEP_TIME)),
        new ExchangeChangeResult(
          triggered.toBuilder().sweep(SweepTransfer.requested(SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT,
            SOME_FUNDING_ADDRESS)).build(),
          new SweepRequested(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS)));

      // when
      var actual = sweepEntered(screened);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseToEnterTheSweepBeforeScreeningCompleted() {
      // given
      var screening = screeningExchange();

      // when / then
      assertThatThrownBy(() -> sweepEntered(screening))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange %s cannot move from DEPOSIT_SCREENING_TRIGGERED to SWEEP_TRIGGERED"
          .formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefuseToRecordTheSweepTwice() {
      // given
      var sweeping = sweepingExchange();

      // when / then
      assertThatThrownBy(() -> sweeping.recordSweep(SOME_FUNDING_ADDRESS))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s is not waiting for its sweep to be recorded".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldCompleteTheSweepWithItsHashAndFee() {
      // given
      var sweeping = sweepingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(settled(sweeping, TransferState.COMPLETED,
        SOME_SWEEP_HASH, SOME_SWEEP_FEE), Exchange.Stage.SWEEP_COMPLETED), null));

      // when
      var actual = swept(sweeping, COMPLETED_SWEEP);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFailTheSweepWhenCustodyReportsItFailed() {
      // given
      var sweeping = sweepingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(settled(sweeping, TransferState.FAILED, null, null),
        Exchange.Stage.SWEEP_FAILED), null));

      // when
      var actual = swept(sweeping, FAILED_SWEEP);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldCompleteTheSweepWhenReportedAfterTheTimeout() {
      // given
      var timedOut = sweepTimedOutExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(settled(timedOut, TransferState.COMPLETED,
        SOME_SWEEP_HASH, SOME_SWEEP_FEE), Exchange.Stage.SWEEP_COMPLETED), null));

      // when
      var actual = swept(timedOut, COMPLETED_SWEEP);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRecordAFailureReportedAfterTheTimeoutWithoutAStageChange() {
      // given
      var timedOut = sweepTimedOutExchange();
      var expected = List.of(new ExchangeChangeResult(settled(timedOut, TransferState.FAILED, null, null), null));

      // when
      var actual = swept(timedOut, FAILED_SWEEP);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldTakeNoStepOnceTheSweepWasReportedFailed() {
      // when
      var actual = sweepRefusedExchange().sweepResultSteps(COMPLETED_SWEEP, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"SWEEP_TRIGGERED",
      "SWEEP_FAILED"}, mode = EnumSource.Mode.EXCLUDE)
    void shouldTakeNoStepForASweepResultOutsideTheSweep(Exchange.Stage stage) {
      // when
      var actual = TransitionTests.inStage(stage).sweepResultSteps(COMPLETED_SWEEP, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldRefuseToSettleWithoutASweep() {
      // given
      var screened = screenedExchange();

      // when / then
      assertThatThrownBy(() -> screened.settleSweep(COMPLETED_SWEEP, SOME_SWEEP_CLOCK))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no sweep".formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldStopInExchangingWithNoSweepWhenTheSweepCouldNotBeRequested() {
      // given
      var screened = screenedExchange();
      var expected = new ExchangeChangeResult(withStages(screened, Exchange.Stage.SWEEP_FAILED),
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.EXCHANGING, SOME_SWEEP_TIME));

      // when
      var actual = screened.failSweepRequest(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldBeDelayedOnceTheSweepCouldNotBeRequested() {
      // when
      var actual = sweepUnrequestedExchange().isDelayed();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldTakeNoStepForATransferResultWhenTheSweepWasNeverRequested() {
      // when
      var actual = sweepUnrequestedExchange().sweepResultSteps(COMPLETED_SWEEP, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldRefuseToStopTheSweepRequestBeforeScreeningCompleted() {
      // given
      var screening = screeningExchange();

      // when / then
      assertThatThrownBy(() -> screening.failSweepRequest(SOME_SWEEP_CLOCK))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange %s cannot move from DEPOSIT_SCREENING_TRIGGERED to SWEEP_FAILED"
          .formatted(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldFailTheSweepAndKeepItRequestedWhenNoResultCameInTime() {
      // given
      var sweeping = sweepingExchange();
      var expected = new ExchangeChangeResult(withStages(sweeping, Exchange.Stage.SWEEP_FAILED), null);

      // when
      var actual = sweeping.failSweep(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldAskForTheVenueCreditOfTheSweepTransaction() {
      // given
      var swept = sweptExchange();
      var expected = new ExchangeChangeResult(withStages(swept, Exchange.Stage.VENUE_CREDIT_TRIGGERED),
        new VenueCreditRequested(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE, Asset.BTC, SOME_SWEEP_HASH));

      // when
      var actual = swept.requestVenueCredit(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseToAskForTheCreditWithoutACompletedSweep() {
      // given
      var withoutSweep = sweptExchange().toBuilder().sweep(null).build();

      // when / then
      assertThatThrownBy(() -> withoutSweep.requestVenueCredit(SOME_SWEEP_CLOCK))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no completed sweep".formatted(SOME_EXCHANGE_ID));
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"VENUE_CREDIT_TRIGGERED", "VENUE_CREDIT_FAILED"})
    void shouldCompleteTheCreditFromTheRequestOrAfterTheTimeout(Exchange.Stage stage) {
      // given
      var crediting = TransitionTests.inStage(stage);
      var expected = List.of(new ExchangeChangeResult(withStages(crediting, Exchange.Stage.VENUE_CREDIT_COMPLETED),
        null));

      // when
      var actual = new ExchangeStateUpdater().apply(crediting, crediting.venueCreditSteps(SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"VENUE_CREDIT_TRIGGERED",
      "VENUE_CREDIT_FAILED"}, mode = EnumSource.Mode.EXCLUDE)
    void shouldTakeNoStepForACreditOutsideTheCreditStep(Exchange.Stage stage) {
      // when
      var actual = TransitionTests.inStage(stage).venueCreditSteps(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldFailTheCreditWhenNoneCameInTime() {
      // given
      var crediting = creditingExchange();
      var expected = new ExchangeChangeResult(withStages(crediting, Exchange.Stage.VENUE_CREDIT_FAILED), null);

      // when
      var actual = crediting.failVenueCredit(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRequestThePostingOfTheSweepAndItsFee() {
      // given
      var credited = creditedExchange();
      var expected = new ExchangeChangeResult(withStages(credited, Exchange.Stage.SWEEP_POSTING_TRIGGERED),
        new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, SOME_SWEPT_AMOUNT,
          SOME_SWEEP_FEE));

      // when
      var actual = credited.requestSweepPosting(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"SWEEP_POSTING_TRIGGERED", "SWEEP_POSTING_FAILED"})
    void shouldCompleteTheSweepPostingWhenPosted(Exchange.Stage stage) {
      // given
      var posting = TransitionTests.inStage(stage);
      var expected = List.of(new ExchangeChangeResult(withStages(posting, Exchange.Stage.SWEEP_POSTING_COMPLETED),
        null));

      // when
      var actual = new ExchangeStateUpdater().apply(posting, posting.sweepPostingSteps(PostingOutcome.POSTED,
        SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFailTheSweepPostingWhenRefused() {
      // given
      var posting = sweepPostingExchange();
      var expected = List.of(new ExchangeChangeResult(withStages(posting.toBuilder()
        .refusedPostings(List.of(SOME_SWEEP_POSTING_REFERENCE)).build(), Exchange.Stage.SWEEP_POSTING_FAILED), null));

      // when
      var actual = new ExchangeStateUpdater().apply(posting, posting.sweepPostingSteps(PostingOutcome.REFUSED,
        SOME_SWEEP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"SWEEP_POSTING_TRIGGERED",
      "SWEEP_POSTING_FAILED"}, mode = EnumSource.Mode.EXCLUDE)
    void shouldTakeNoStepForAPostingResultOutsideTheSweepPosting(Exchange.Stage stage) {
      // when
      var actual = TransitionTests.inStage(stage).sweepPostingSteps(PostingOutcome.POSTED, SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldFailTheSweepPostingWhenNoResultCameInTime() {
      // given
      var posting = sweepPostingExchange();
      var expected = new ExchangeChangeResult(withStages(posting, Exchange.Stage.SWEEP_POSTING_FAILED), null);

      // when
      var actual = posting.failSweepPosting(SOME_SWEEP_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldHaveTheStageHistoryOfASweptDeposit() {
      // given
      var expected = List.of(Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.SWEEP_TRIGGERED,
        Exchange.Stage.SWEEP_COMPLETED, Exchange.Stage.VENUE_CREDIT_TRIGGERED, Exchange.Stage.VENUE_CREDIT_COMPLETED,
        Exchange.Stage.SWEEP_POSTING_TRIGGERED, Exchange.Stage.SWEEP_POSTING_COMPLETED);

      // when
      var actual = sweepPostedExchange();

      // then
      var stages = actual.stageHistory().stream().map(StageHistory::stage).toList();
      assertThat(stages.subList(stages.size() - expected.size(), stages.size())).isEqualTo(expected);
    }

    private static Exchange settled(Exchange exchange, TransferState state, @Nullable String hash,
      @Nullable CryptoAmount fee) {
      var sweep = Objects.requireNonNull(exchange.sweep());
      return exchange.toBuilder().sweep(new SweepTransfer(sweep.reference(), 1, sweep.amount(),
        sweep.destinationAddress(), state, hash, fee)).build();
    }

    private static Exchange withStages(Exchange exchange, Exchange.Stage... stages) {
      var history = new ArrayList<>(exchange.stageHistory());
      for (var stage : stages) {
        history.add(StageHistory.newStage(stage, SOME_SWEEP_TIME));
      }
      return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
    }
  }

  @Nested
  class WhenExpired {

    @Test
    void shouldMoveAWaitingExchangeToExpiredAndPublishItsStatus() {
      // given
      var created = createdExchange();
      var expired = created.toBuilder()
        .creationIpKey(null)
        .stageHistory(List.of(created.stageHistory().getFirst(),
          StageHistory.newStage(Exchange.Stage.EXPIRED, SOME_EXPIRY_TIME)))
        .build();
      var expected = List.of(new ExchangeChangeResult(expired,
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.EXPIRED, SOME_EXPIRY_TIME)));

      // when
      var actual = new ExchangeStateUpdater().apply(created, created.expirySteps(SOME_EXPIRY_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldShowStatusExpired() {
      // when
      var actual = expiredExchange().status();

      // then
      assertThat(actual).isEqualTo(Exchange.Status.EXPIRED);
    }

    @Test
    void shouldTakeNoStepWhenAlreadyExpired() {
      // when
      var actual = expiredExchange().expirySteps(SOME_EXPIRY_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldTakeNoStepOnceADepositIsRecorded() {
      // when
      var actual = confirmingExchange().expirySteps(SOME_EXPIRY_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldEndTheLateDepositWindowSevenDaysAfterTheDeadline() {
      // when
      var actual = expiredExchange().lateDepositDeadline(SOME_LATE_DEPOSIT_WINDOW);

      // then
      assertThat(actual).isEqualTo(SOME_LATE_DEPOSIT_DEADLINE);
    }

    @Test
    void shouldReturnToConfirmingOnALateDeposit() {
      // given
      var expired = expiredExchange();
      var lateClock = Clock.fixed(SOME_EXPIRY_TIME.plus(Duration.ofDays(3)), ZoneOffset.UTC);
      var confirming = expired.toBuilder()
        .deposit(new Deposit(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 0, 2))
        .stageHistory(List.of(expired.stageHistory().get(0), expired.stageHistory().get(1),
          StageHistory.newStage(Exchange.Stage.DEPOSIT_CONFIRMING, lateClock.instant())))
        .build();
      var expected = List.of(new ExchangeChangeResult(confirming,
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.CONFIRMING, lateClock.instant())));

      // when
      var actual = new ExchangeStateUpdater().apply(expired,
        expired.depositSteps(seenDeposit(0), REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, lateClock));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldOpenAnExtraDepositForALateDepositInAnotherAsset() {
      // given
      var exchange = expiredExchange();
      var seen = wrongAssetSeen(0);
      var opened = exchange.toBuilder().extraDeposits(List.of(firstSeenBy(exchange, seen))).build();
      var expected = List.of(
        new ExchangeChangeResult(opened, new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID)),
        new ExchangeChangeResult(opened, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.VERIFYING,
          SOME_DEPOSIT_TIME)));

      // when
      var actual = depositSeen(exchange, seen, REQUIRED_CONFIRMATIONS);

      // then
      assertThat(actual).isEqualTo(expected);
      assertThat(opened.verifyingReason()).isEqualTo(VerifyingReason.IRREGULAR_DEPOSIT);
    }
  }

  @Nested
  class WhenDepositDropped {

    @Test
    void shouldReturnAConfirmingExchangeToWaitingWithoutItsDepositAndPublishItsStatus() {
      // given
      var confirming = confirmingExchange();
      var waiting = confirming.toBuilder()
        .deposit(null)
        .stageHistory(List.of(confirming.stageHistory().get(0), confirming.stageHistory().get(1),
          StageHistory.newStage(Exchange.Stage.AWAITING_DEPOSIT, SOME_DROP_TIME)))
        .build();
      var expected = List.of(new ExchangeChangeResult(waiting,
        new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.WAITING, SOME_DROP_TIME)));

      // when
      var actual = new ExchangeStateUpdater().apply(confirming,
        confirming.dropSteps(SOME_TRANSFER_ID, SOME_DROP_CLOCK));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldKeepItsDepositAddressAndDeadline() {
      // when
      var actual = droppedExchange();

      // then
      assertThat(List.<Object>of(actual.depositAddress(), actual.depositDeadline()))
        .containsExactly(SOME_DEPOSIT_ADDRESS, SOME_DEPOSIT_DEADLINE);
    }

    @Test
    void shouldTakeNoStepForTheDropOfAnotherTransfer() {
      // when
      var actual = confirmingExchange().dropSteps(OTHER_TRANSFER_ID, SOME_DROP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldTakeNoStepWhenTheDropIsAppliedAgain() {
      // when
      var actual = droppedExchange().dropSteps(SOME_TRANSFER_ID, SOME_DROP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldTakeNoStepOnceTheDepositHasItsConfirmations() {
      // when
      var actual = confirmedExchange().dropSteps(SOME_TRANSFER_ID, SOME_DROP_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldTakeANewDepositAsItsFirstOnceWaitingAgain() {
      // given
      var dropped = droppedExchange();
      var replacement = new SeenDeposit(OTHER_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 0);

      // when
      var actual = dropped.fitOf(replacement);

      // then
      assertThat(actual).isEqualTo(DepositFit.FITS);
    }

    @Test
    void shouldExpireAgainOnceWaiting() {
      // given
      var dropped = droppedExchange();

      // when
      var actual = new ExchangeStateUpdater().apply(dropped, dropped.expirySteps(SOME_EXPIRY_CLOCK));

      // then
      assertThat(actual.getLast().exchange().stageHistory()).extracting(StageHistory::stage).containsExactly(
        Exchange.Stage.AWAITING_DEPOSIT, Exchange.Stage.DEPOSIT_CONFIRMING, Exchange.Stage.AWAITING_DEPOSIT,
        Exchange.Stage.EXPIRED);
    }

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldSayWhatADropOfTheRecordedTransferMeansInEachStage(Exchange.Stage stage) {
      // given
      var expected = switch (stage) {
        case AWAITING_DEPOSIT, EXPIRED -> DropFit.NOT_RECORDED;
        case DEPOSIT_CONFIRMING -> DropFit.RETURNS_TO_WAITING;
        default -> DropFit.AFTER_CONFIRMATION;
      };

      // when
      var actual = TransitionTests.inStage(stage).dropFitOf(SOME_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(expected);
    }
  }

  @Nested
  class LateDepositWindowTests {

    @ParameterizedTest
    @ValueSource(strings = {"PT0S", "-PT1H"})
    void shouldRefuseAWindowThatIsNotPositive(String duration) {
      // when / then
      assertThatThrownBy(() -> new LateDepositWindow(Duration.parse(duration)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("A late-deposit window is positive, got " + Duration.parse(duration));
    }
  }

  @Nested
  class DepositFitTests {

    @Test
    void shouldFitAnExpiredExchangeInItsAsset() {
      // when
      var actual = expiredExchange().fitOf(seenDeposit(0));

      // then
      assertThat(actual).isEqualTo(DepositFit.FITS);
    }

    @Test
    void shouldFitAWaitingExchangeInItsAsset() {
      // when
      var actual = createdExchange().fitOf(seenDeposit(0));

      // then
      assertThat(actual).isEqualTo(DepositFit.FITS);
    }

    @Test
    void shouldFitMoreConfirmationsOfTheRecordedTransfer() {
      // when
      var actual = confirmingExchange().fitOf(seenDeposit(2));

      // then
      assertThat(actual).isEqualTo(DepositFit.FITS);
    }

    @Test
    void shouldNameAnotherAssetAnExtraDeposit() {
      // given
      var seen = new SeenDeposit(OTHER_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("10", Asset.ETH), 0);

      // when
      var actual = confirmingExchange().fitOf(seen);

      // then
      assertThat(actual).isEqualTo(DepositFit.EXTRA_DEPOSIT);
    }

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldNameAnotherAssetAnExtraDepositInEveryStage(Exchange.Stage stage) {
      // given
      var seen = new SeenDeposit(OTHER_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("10", Asset.ETH), 0);

      // when
      var actual = TransitionTests.inStage(stage).fitOf(seen);

      // then
      assertThat(actual).isEqualTo(DepositFit.EXTRA_DEPOSIT);
    }

    @Test
    void shouldNameAnotherTransferOfAnUnconfirmedDepositACandidate() {
      // given
      var seen = new SeenDeposit(OTHER_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 1);

      // when
      var actual = confirmingExchange().fitOf(seen);

      // then
      assertThat(actual).isEqualTo(DepositFit.CANDIDATE);
    }

    @Test
    void shouldNameAnotherTransferOfAConfirmedDeposit() {
      // given
      var seen = new SeenDeposit(OTHER_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 9);

      // when
      var actual = confirmedExchange().fitOf(seen);

      // then
      assertThat(actual).isEqualTo(DepositFit.EXTRA_DEPOSIT);
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"AWAITING_DEPOSIT", "DEPOSIT_CONFIRMING",
      "EXPIRED"}, mode = EnumSource.Mode.EXCLUDE)
    void shouldNameAnotherTransferAfterConfirmationAnExtraDepositWhateverTheStage(Exchange.Stage stage) {
      // given
      var seen = new SeenDeposit(OTHER_TRANSFER_ID, SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC), 9);

      // when
      var actual = TransitionTests.inStage(stage).fitOf(seen);

      // then
      assertThat(actual).isEqualTo(DepositFit.EXTRA_DEPOSIT);
    }

    @Test
    void shouldNameAReportWithNoMoreConfirmations() {
      // when
      var actual = confirmingExchange().fitOf(seenDeposit(1));

      // then
      assertThat(actual).isEqualTo(DepositFit.NOT_NEWER);
    }

    @Test
    void shouldNameAReportAfterConfirmation() {
      // when
      var actual = confirmedExchange().fitOf(seenDeposit(5));

      // then
      assertThat(actual).isEqualTo(DepositFit.ALREADY_CONFIRMED);
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"AWAITING_DEPOSIT", "DEPOSIT_CONFIRMING", "DEPOSIT_CONFIRMED",
      "EXPIRED"}, mode = EnumSource.Mode.EXCLUDE)
    void shouldNameAReportDuringOrAfterThePostingAndScreeningAfterConfirmation(Exchange.Stage stage) {
      // when
      var actual = TransitionTests.inStage(stage).fitOf(seenDeposit(5));

      // then
      assertThat(actual).isEqualTo(DepositFit.ALREADY_CONFIRMED);
    }
  }

  @Nested
  class DepositProgressTests {

    @Test
    void shouldBeWaitingWhenExpired() {
      // when
      var actual = expiredExchange().depositProgress();

      // then
      assertThat(actual).isEqualTo(DepositProgress.WAITING);
    }

    @Test
    void shouldBeWaitingBeforeADeposit() {
      // when
      var actual = createdExchange().depositProgress();

      // then
      assertThat(actual).isEqualTo(DepositProgress.WAITING);
    }

    @Test
    void shouldBeConfirmingWhileConfirmationsAreBelowTheCount() {
      // when
      var actual = confirmingExchange().depositProgress();

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMING);
    }

    @Test
    void shouldBeConfirmedOnceTheyReachIt() {
      // when
      var actual = confirmedExchange().depositProgress();

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"AWAITING_DEPOSIT", "DEPOSIT_CONFIRMING", "DEPOSIT_CONFIRMED",
      "EXPIRED"}, mode = EnumSource.Mode.EXCLUDE)
    void shouldStayConfirmedDuringAndAfterThePostingAndScreening(Exchange.Stage stage) {
      // when
      var actual = TransitionTests.inStage(stage).depositProgress();

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
    }

    @Test
    void shouldShowStatusConfirmingOnceConfirmed() {
      // when
      var actual = confirmedExchange().status();

      // then
      assertThat(actual).isEqualTo(Exchange.Status.CONFIRMING);
    }
  }

  @Nested
  class WhenBuiltWrong {

    @Test
    void shouldRefuseAnEmptyStageHistory() {
      // given
      var builder = createdExchange().toBuilder().stageHistory(List.of());

      // when / then
      assertThatThrownBy(builder::build)
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("An Exchange has at least one Stage");
    }
  }

  private record Amounts(Side side, CryptoAmount send, CryptoAmount receive) {
  }

  private record Times(Instant createdAt, Instant depositDeadline) {
  }

  private record VersionAndVariant(int version, int variant) {
  }

  @Nested
  class WhenConverting {

    @Nested
    class WhenRequestingAnOrder {

      @Test
      void shouldRecordTheFirstOrderOfTheSweptAmountAndRequestIt() {
        // given
        var posted = sweepPostedExchange();
        var order = VenueOrder.requested(1, FIRST_ORDER_REFERENCE, SOME_SWEPT_AMOUNT, Asset.ETH);
        var expected = List.of(new ExchangeChangeResult(withStages(withOrders(posted, order),
          Exchange.Stage.VENUE_ORDER_TRIGGERED),
          new VenueOrderRequested(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, SOME_SWEPT_AMOUNT, Asset.ETH)));

        // when
        var actual = venueOrderRequested(posted, 1);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }

      @Test
      void shouldRecordTheNextOrderOfTheTradableRemainderOnceThePostingIsRecorded() {
        // given
        var posted = firstOrderPostedExchange();
        var second = VenueOrder.requested(2, SECOND_ORDER_REFERENCE, btc("0.19"), Asset.ETH);
        var expected = List.of(new ExchangeChangeResult(withStages(withOrders(posted, posted.venueOrders().getFirst(),
          second), Exchange.Stage.VENUE_ORDER_TRIGGERED),
          new VenueOrderRequested(SOME_EXCHANGE_ID, SECOND_ORDER_REFERENCE, btc("0.19"), Asset.ETH)));

        // when
        var actual = venueOrderRequested(posted, 2);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }

      @Test
      void shouldRequestTheNextOrderAtOnceWhenAnOrderHadNothingToRecord() {
        // given
        var unfilled = firstOrderSettledExchange(UNFILLED_ORDER);

        // when
        var actual = ordering(unfilled, 2).lastVenueOrder();

        // then
        assertThat(actual).isEqualTo(VenueOrder.requested(2, SECOND_ORDER_REFERENCE, btc("0.5"), Asset.ETH));
      }

      static Stream<Arguments> ordersOutOfTurn() {
        return Stream.of(
          Arguments.of("a second order before the first", (Supplier<Exchange>) () -> sweepPostedExchange(), 2),
          Arguments.of("a first order again", (Supplier<Exchange>) () -> firstOrderPostedExchange(), 1),
          Arguments.of("before the Posting is recorded",
            (Supplier<Exchange>) () -> firstOrderSettledExchange(PART_FILLED_ORDER), 2),
          Arguments.of("after a filled order", (Supplier<Exchange>) () -> firstOrderSettledExchange(FILLED_ORDER), 2),
          Arguments.of("after a failed order", (Supplier<Exchange>) () -> firstOrderSettledExchange(FAILED_ORDER), 2),
          Arguments.of("a third order after the first", (Supplier<Exchange>) () -> firstOrderPostedExchange(), 3));
      }

      @ParameterizedTest(name = "{0}")
      @MethodSource("ordersOutOfTurn")
      void shouldRefuseAnOrderOutOfTurn(String name, Supplier<Exchange> exchange, int number) {
        // given
        var current = exchange.get();

        // when / then
        assertThatThrownBy(() -> current.venueOrderSteps(number, SOME_SWEEP_CLOCK))
          .isInstanceOf(IllegalStateException.class)
          .hasMessage("Exchange %s cannot request Venue Order %d in %s".formatted(SOME_EXCHANGE_ID, number,
            current.getCurrentState()));
      }

      @Test
      void shouldStopAtTheCapWithNothingRequested() {
        // given
        var posted = firstOrderPostedExchange();
        var expected = new ExchangeChangeResult(withStages(posted, Exchange.Stage.VENUE_ORDER_FAILED), null);

        // when
        var actual = posted.stopAtVenueOrderCap(SOME_SWEEP_CLOCK);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }
    }

    @Nested
    class WhenAnOrderSettles {

      @Test
      void shouldRecordACompletedOrderAndCompleteTheStep() {
        // given
        var ordering = firstOrderingExchange();
        var completed = ordering.venueOrders().getFirst().settled(PART_FILLED_ORDER);
        var expected = List.of(new ExchangeChangeResult(withStages(withOrders(ordering, completed),
          Exchange.Stage.VENUE_ORDER_COMPLETED), null));

        // when
        var actual = venueOrderSettled(ordering, 1, PART_FILLED_ORDER);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }

      @Test
      void shouldApplyACompletedResultThatCameAfterTheTimeout() {
        // given
        var timedOut = firstOrderTimedOutExchange();
        var completed = timedOut.venueOrders().getFirst().settled(FILLED_ORDER);
        var expected = List.of(new ExchangeChangeResult(withStages(withOrders(timedOut, completed),
          Exchange.Stage.VENUE_ORDER_COMPLETED), null));

        // when
        var actual = venueOrderSettled(timedOut, 1, FILLED_ORDER);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }

      @Test
      void shouldFailTheStepForAFailedOrder() {
        // given
        var ordering = firstOrderingExchange();
        var failed = ordering.venueOrders().getFirst().settled(FAILED_ORDER);
        var expected = List.of(new ExchangeChangeResult(withStages(withOrders(ordering, failed),
          Exchange.Stage.VENUE_ORDER_FAILED), null));

        // when
        var actual = venueOrderSettled(ordering, 1, FAILED_ORDER);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }

      @Test
      void shouldOnlyRecordAFailedResultThatCameAfterTheTimeout() {
        // given
        var timedOut = firstOrderTimedOutExchange();
        var failed = timedOut.venueOrders().getFirst().settled(FAILED_ORDER);
        var expected = List.of(new ExchangeChangeResult(withOrders(timedOut, failed), null));

        // when
        var actual = venueOrderSettled(timedOut, 1, FAILED_ORDER);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }

      @Test
      void shouldRecordTheSecondOrderBesideTheFirst() {
        // given
        var ordering = secondOrderingExchange();

        // when
        var actual = settled(ordering, 2, FILLED_SECOND_ORDER).venueOrders();

        // then
        assertThat(actual).isEqualTo(List.of(ordering.venueOrders().getFirst(),
          ordering.venueOrders().getLast().settled(FILLED_SECOND_ORDER)));
      }

      static Stream<Arguments> resultsThatChangeNothing() {
        return Stream.of(
          Arguments.of("a result applied again", (Supplier<Exchange>) () -> firstOrderSettledExchange(FILLED_ORDER), 1),
          Arguments.of("a result of an earlier order", (Supplier<Exchange>) () -> secondOrderingExchange(), 1),
          Arguments.of("a result of an order not requested", (Supplier<Exchange>) () -> firstOrderingExchange(), 2),
          Arguments.of("a result before any order", (Supplier<Exchange>) () -> sweepPostedExchange(), 1));
      }

      @ParameterizedTest(name = "{0}")
      @MethodSource("resultsThatChangeNothing")
      void shouldTakeNoStepForAResultItDoesNotWaitFor(String name, Supplier<Exchange> exchange, int number) {
        // when
        var actual = exchange.get().venueOrderResultSteps(number, FILLED_ORDER, SOME_SWEEP_CLOCK);

        // then
        assertThat(actual).isEmpty();
      }

      @Test
      void shouldFailTheStepWhenNoResultCameInTime() {
        // given
        var ordering = firstOrderingExchange();
        var expected = new ExchangeChangeResult(withStages(ordering, Exchange.Stage.VENUE_ORDER_FAILED), null);

        // when
        var actual = ordering.failVenueOrder(SOME_SWEEP_CLOCK);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }
    }

    @Nested
    class WhenPostingAnOrder {

      @Test
      void shouldRequestTheFillAndLeftoverOfTheOrder() {
        // given
        var completed = firstOrderSettledExchange(PART_FILLED_ORDER);
        var expected = new ExchangeChangeResult(withStages(completed, Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED),
          new VenueOrderPostingRequested(SOME_EXCHANGE_ID, FIRST_ORDER_POSTING_REFERENCE, 1, btc("0.3"), eth("4.8"),
            eth("0.0048"), btc("0.01")));

        // when
        var actual = completed.requestVenueOrderPosting(1, SOME_SWEEP_CLOCK);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }

      @Test
      void shouldRefuseThePostingOfAnOrderWithNothingToRecord() {
        // given
        var unfilled = firstOrderSettledExchange(UNFILLED_ORDER);

        // when / then
        assertThatThrownBy(() -> unfilled.requestVenueOrderPosting(1, SOME_SWEEP_CLOCK))
          .isInstanceOf(IllegalStateException.class)
          .hasMessage("Exchange %s has no Venue Order 1 to record".formatted(SOME_EXCHANGE_ID));
      }

      @Test
      void shouldCompleteTheStepWhenRecorded() {
        // given
        var posting = firstOrderPostingExchange();
        var expected = List.of(new ExchangeChangeResult(withStages(posting,
          Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED), null));

        // when
        var actual = new ExchangeStateUpdater().apply(posting, posting.venueOrderPostingSteps(1, PostingOutcome.POSTED,
          SOME_SWEEP_CLOCK));

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }

      @Test
      void shouldCompleteTheStepWhenRecordedAfterTheTimeout() {
        // given
        var failed = firstOrderPostingFailedExchange();
        var expected = List.of(new ExchangeChangeResult(withStages(failed,
          Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED), null));

        // when
        var actual = new ExchangeStateUpdater().apply(failed, failed.venueOrderPostingSteps(1, PostingOutcome.POSTED,
          SOME_SWEEP_CLOCK));

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }

      @Test
      void shouldFailTheStepWhenRefused() {
        // given
        var posting = firstOrderPostingExchange();
        var expected = List.of(new ExchangeChangeResult(withStages(posting.toBuilder()
          .refusedPostings(List.of(FIRST_ORDER_POSTING_REFERENCE)).build(), Exchange.Stage.VENUE_ORDER_POSTING_FAILED),
          null));

        // when
        var actual = new ExchangeStateUpdater().apply(posting, posting.venueOrderPostingSteps(1,
          PostingOutcome.REFUSED, SOME_SWEEP_CLOCK));

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
      }

      static Stream<Arguments> postingResultsThatChangeNothing() {
        return Stream.of(
          Arguments.of("recorded again", (Supplier<Exchange>) () -> firstOrderPostedExchange(), 1,
            PostingOutcome.POSTED),
          Arguments.of("of another order", (Supplier<Exchange>) () -> firstOrderPostingExchange(), 2,
            PostingOutcome.POSTED),
          Arguments.of("of an earlier order", (Supplier<Exchange>) () -> secondOrderingExchange(), 1,
            PostingOutcome.POSTED));
      }

      @ParameterizedTest(name = "{0}")
      @MethodSource("postingResultsThatChangeNothing")
      void shouldTakeNoStepForAPostingResultItDoesNotWaitFor(String name, Supplier<Exchange> exchange, int number,
        PostingOutcome outcome) {
        // when
        var actual = exchange.get().venueOrderPostingSteps(number, outcome, SOME_SWEEP_CLOCK);

        // then
        assertThat(actual).isEmpty();
      }

      static Stream<Arguments> postingsRequested() {
        return Stream.of(
          Arguments.of("before it", (Supplier<Exchange>) () -> firstOrderSettledExchange(PART_FILLED_ORDER), 1, false),
          Arguments.of("while it waits", (Supplier<Exchange>) () -> firstOrderPostingExchange(), 1, true),
          Arguments.of("once failed", (Supplier<Exchange>) () -> firstOrderPostingFailedExchange(), 1, true),
          Arguments.of("once recorded", (Supplier<Exchange>) () -> firstOrderPostedExchange(), 1, true),
          Arguments.of("once the next order is requested", (Supplier<Exchange>) () -> secondOrderingExchange(), 1,
            true),
          Arguments.of("for an order not requested", (Supplier<Exchange>) () -> firstOrderPostedExchange(), 2, false));
      }

      @ParameterizedTest(name = "{0}")
      @MethodSource("postingsRequested")
      void shouldTellWhetherThePostingWasRequested(String name, Supplier<Exchange> exchange, int number,
        boolean requested) {
        // when
        var actual = exchange.get().hasRequestedVenueOrderPosting(number);

        // then
        assertThat(actual).isEqualTo(requested);
      }
    }

    @Test
    void shouldEnterTheSameFourStagesForARepricedOrder() {
      // given
      var completed = settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER);
      var secondPosted = posted(posting(completed, 2), 2);
      var sweepStages = sweepPostedExchange().stageHistory().size();

      // when
      var actual = secondPosted.stageHistory().stream().skip(sweepStages).map(StageHistory::stage).toList();

      // then
      assertThat(actual).isEqualTo(List.of(Exchange.Stage.VENUE_ORDER_TRIGGERED, Exchange.Stage.VENUE_ORDER_COMPLETED,
        Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED, Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED,
        Exchange.Stage.VENUE_ORDER_TRIGGERED, Exchange.Stage.VENUE_ORDER_COMPLETED,
        Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED, Exchange.Stage.VENUE_ORDER_POSTING_COMPLETED));
    }

    @Test
    void shouldGiveEachOrderAReferenceWithItsNumber() {
      // when
      var actual = sweepPostedExchange().referenceOf(Exchange.Stage.VENUE_ORDER_TRIGGERED, 12);

      // then
      assertThat(actual).isEqualTo(SOME_EXCHANGE_ID + ":VENUE_ORDER_TRIGGERED:12");
    }

    private static Exchange withOrders(Exchange exchange, VenueOrder... orders) {
      return exchange.toBuilder().venueOrders(List.of(orders)).build();
    }

    private static Exchange withStages(Exchange exchange, Exchange.Stage... stages) {
      var history = new ArrayList<>(exchange.stageHistory());
      for (var stage : stages) {
        history.add(StageHistory.newStage(stage, SOME_SWEEP_TIME));
      }
      return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
    }
  }

  @Nested
  class CooldownTests {

    static Stream<Arguments> finishedWithTheirAddress() {
      return Stream.of(
        Arguments.of(Exchange.Stage.PAYOUT_POSTING_COMPLETED,
          (Supplier<Exchange>) () -> payoutPostedExchange()),
        Arguments.of(Exchange.Stage.PAYOUT_POSTING_FAILED,
          (Supplier<Exchange>) () -> payoutPostingFailedExchange()),
        Arguments.of(Exchange.Stage.REFUND_POSTING_COMPLETED,
          (Supplier<Exchange>) () -> refundPostedExchange()),
        Arguments.of(Exchange.Stage.REFUND_POSTING_FAILED,
          (Supplier<Exchange>) () -> refundPostingFailedExchange()),
        Arguments.of(Exchange.Stage.EXPIRED,
          (Supplier<Exchange>) () -> expiredExchange()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("finishedWithTheirAddress")
    void shouldStartTheCooldownWithNoStageChangeAndNoEvent(Exchange.Stage stage, Supplier<Exchange> finished) {
      // given
      var exchange = finished.get();
      var expected = new ExchangeChangeResult(exchange.toBuilder()
        .depositAddressCooldown(DepositAddressCooldown.endingAt(SOME_COOLDOWN_END)).build(), null);

      // when
      var actual = exchange.startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW, SOME_COOLDOWN_START_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldStartTheCooldownOfAnExpiredExchangeAsItsLateDepositWindowEnds() {
      // given
      var expired = expiredExchange();
      var atTheEnd = Clock.fixed(SOME_LATE_DEPOSIT_DEADLINE, ZoneOffset.UTC);
      var expected = new ExchangeChangeResult(expired.toBuilder().depositAddressCooldown(
        DepositAddressCooldown.endingAt(SOME_LATE_DEPOSIT_DEADLINE.plus(Duration.ofDays(7)))).build(), null);

      // when
      var actual = expired.startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW, atTheEnd);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseToStartTheCooldownWhileSweeping() {
      // given
      var sweeping = sweepingExchange();

      // when / then
      assertThatThrownBy(() -> sweeping.startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW,
        SOME_COOLDOWN_START_CLOCK))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID + " cannot start the Deposit Address cooldown in SWEEP_TRIGGERED");
    }

    @Test
    void shouldRefuseToStartTheCooldownOfAnExpiredExchangeBeforeItsLateDepositWindowEnds() {
      // given
      var expired = expiredExchange();
      var justBefore = Clock.fixed(SOME_LATE_DEPOSIT_DEADLINE.minusNanos(1000), ZoneOffset.UTC);

      // when / then
      assertThatThrownBy(() -> expired.startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW, justBefore))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID + " cannot start the Deposit Address cooldown in EXPIRED");
    }

    @Test
    void shouldRefuseToStartTheCooldownTwice() {
      // given
      var cooling = finishedCoolingExchange();

      // when / then
      assertThatThrownBy(() -> cooling.startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW,
        SOME_COOLDOWN_END_CLOCK))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID
          + " cannot start the Deposit Address cooldown in PAYOUT_POSTING_COMPLETED");
    }

    @Test
    void shouldRecordAndRequestTheReleaseOnceTheCooldownEnds() {
      // given
      var cooling = finishedCoolingExchange();
      var expected = new ExchangeChangeResult(cooling.toBuilder().depositAddressCooldown(
        DepositAddressCooldown.endingAt(SOME_COOLDOWN_END).released(SOME_COOLDOWN_END)).build(),
        new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));

      // when
      var actual = cooling.releaseAddress(SOME_COOLDOWN_END_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseTheReleaseBeforeTheCooldownEnds() {
      // given
      var cooling = finishedCoolingExchange();
      var justBefore = Clock.fixed(SOME_COOLDOWN_END.minusNanos(1000), ZoneOffset.UTC);

      // when / then
      assertThatThrownBy(() -> cooling.releaseAddress(justBefore))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID + " cannot release its Deposit Address in PAYOUT_POSTING_COMPLETED");
    }

    @Test
    void shouldRefuseTheReleaseOfAnAddressAnotherTransferKeeps() {
      // given
      var held = addressKeptExchange();

      // when / then
      assertThatThrownBy(() -> held.releaseAddress(SOME_COOLDOWN_END_CLOCK))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID + " cannot release its Deposit Address in PAYOUT_POSTING_COMPLETED");
    }

    @Test
    void shouldRefuseTheReleaseWithNoCooldown() {
      // given
      var finished = payoutPostedExchange();

      // when / then
      assertThatThrownBy(() -> finished.releaseAddress(SOME_COOLDOWN_END_CLOCK))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID + " cannot release its Deposit Address in PAYOUT_POSTING_COMPLETED");
    }

    @Test
    void shouldRefuseASecondRelease() {
      // given
      var released = releasedExchange();

      // when / then
      assertThatThrownBy(() -> released.releaseAddress(SOME_COOLDOWN_END_CLOCK))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID + " cannot release its Deposit Address in PAYOUT_POSTING_COMPLETED");
    }

    @Test
    void shouldRecordTheTransferKeepingTheAddressWithNoEvent() {
      // given
      var cooling = finishedCoolingExchange();
      var expected = new ExchangeChangeResult(cooling.toBuilder().depositAddressCooldown(
        DepositAddressCooldown.endingAt(SOME_COOLDOWN_END).heldBy(SOME_KEEPING_TRANSFER_ID, SOME_COOLDOWN_START))
        .build(), null);

      // when
      var actual = cooling.holdAddress(SOME_KEEPING_TRANSFER_ID, SOME_COOLDOWN_START_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldKeepTheFirstTransferKeepingTheAddress() {
      // given
      var held = addressKeptExchange();
      var expected = new ExchangeChangeResult(held, null);

      // when
      var actual = held.holdAddress(SOME_TRANSFER_ID, SOME_COOLDOWN_END_CLOCK);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldRefuseToKeepTheAddressWithNoCooldown() {
      // given
      var finished = payoutPostedExchange();

      // when / then
      assertThatThrownBy(() -> finished.holdAddress(SOME_KEEPING_TRANSFER_ID, SOME_COOLDOWN_START_CLOCK))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID + " cannot keep its Deposit Address in PAYOUT_POSTING_COMPLETED");
    }

    @Test
    void shouldRefuseToKeepAnAddressReleasedAlready() {
      // given
      var released = releasedExchange();

      // when / then
      assertThatThrownBy(() -> released.holdAddress(SOME_KEEPING_TRANSFER_ID, SOME_COOLDOWN_END_CLOCK))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID + " cannot keep its Deposit Address in PAYOUT_POSTING_COMPLETED");
    }
  }

  @Nested
  class HoldingTests {

    @Test
    void shouldDueTheMoveTheDelayAfterRefundPendingWasEntered() {
      // when
      var actual = refundAddressMissingExchange().holdingMoveDueAt(SOME_HOLDING_MOVE_DELAY);

      // then
      assertThat(actual).isEqualTo(SOME_REFUND_TIME.plus(Duration.ofDays(7)));
    }

    @Test
    void shouldDueTheMoveEvenWithARefundAddressNotYetSignalled() {
      // when
      var actual = refundAddressGivenExchange().holdingMoveDueAt(SOME_HOLDING_MOVE_DELAY);

      // then
      assertThat(actual).isEqualTo(SOME_REFUND_TIME.plus(Duration.ofDays(7)));
    }

    @Test
    void shouldDueNoMoveOutsideRefundPending() {
      // when
      var actual = holdingMovingExchange().holdingMoveDueAt(SOME_HOLDING_MOVE_DELAY);

      // then
      assertThat(actual).isNull();
    }

    @Test
    void shouldMoveADepositLargerThanBothFees() {
      // when
      var actual = refundAddressMissingExchange().canMoveToHolding(SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNotMoveADepositOfExactlyBothFees() {
      // when
      var actual = refundAddressMissingExchange().canMoveToHolding(btc("0.25"));

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldRecordTheMoveOfTheDepositLessTheFeeWithNoStatusChange() {
      // given
      var exchange = refundAddressMissingExchange();

      // when
      var actual = exchange.requestHoldingMove(SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_CLOCK);

      // then
      var expected = new ExchangeChangeResult(actual.exchange(),
        new HoldingMoveRequested(SOME_EXCHANGE_ID, SOME_HOLDING_MOVE_REFERENCE, SOME_MOVED_AMOUNT));
      assertThat(actual).isEqualTo(expected);
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.HOLDING_MOVE_TRIGGERED);
      assertThat(actual.exchange().status()).isEqualTo(Exchange.Status.REFUND_PENDING);
      assertThat(actual.exchange().holdingMove()).isEqualTo(
        HoldingMove.requested(SOME_HOLDING_MOVE_REFERENCE, SOME_MOVED_AMOUNT, SOME_REFUND_FEE_ESTIMATE));
    }

    @Test
    void shouldMoveATokenDepositWholeWithNothingWithheld() {
      // given
      var token = tokenRefundAddressMissingExchange("100");

      // when
      var actual = token.requestHoldingMove(null, SOME_HOLDING_MOVE_CLOCK);

      // then
      assertThat(actual.event()).isEqualTo(new HoldingMoveRequested(SOME_EXCHANGE_ID, SOME_HOLDING_MOVE_REFERENCE,
        cryptoAmount("100", Asset.USDT)));
      assertThat(actual.exchange().holdingMove()).isEqualTo(HoldingMove.requested(SOME_HOLDING_MOVE_REFERENCE,
        cryptoAmount("100", Asset.USDT), cryptoAmount("0", Asset.USDT)));
    }

    @Test
    void shouldMoveAnyTokenDepositAsNoFeeIsWithheld() {
      // when
      var actual = tokenRefundAddressMissingExchange("0.01").canMoveToHolding(null);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldMoveAnEthDepositLessItsFee() {
      // given
      var ethDeposit = ethRefundAddressMissingExchange("1");

      // when
      var actual = ethDeposit.requestHoldingMove(cryptoAmount("0.002", Asset.ETH), SOME_HOLDING_MOVE_CLOCK);

      // then
      assertThat(actual.exchange().holdingMove()).isEqualTo(HoldingMove.requested(SOME_HOLDING_MOVE_REFERENCE,
        cryptoAmount("0.998", Asset.ETH), cryptoAmount("0.002", Asset.ETH)));
    }

    @Test
    void shouldRefuseABtcMoveWithNoFeeEstimate() {
      // given
      var exchange = refundAddressMissingExchange();

      // when / then
      assertThatThrownBy(() -> exchange.requestHoldingMove(null, SOME_HOLDING_MOVE_CLOCK))
        .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRefuseAMoveWithARefundAddressOnFile() {
      // given
      var exchange = refundAddressGivenExchange();

      // when / then
      assertThatThrownBy(() -> exchange.requestHoldingMove(SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_CLOCK))
        .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldRefuseAMoveOutsideRefundPending() {
      // given
      var exchange = screenedExchangeWithoutRefundAddress();

      // when / then
      assertThatThrownBy(() -> exchange.requestHoldingMove(SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_CLOCK))
        .isInstanceOf(ExchangeStateMachineException.class);
    }

    @Test
    void shouldCompleteTheMoveWithItsHashAndFee() {
      // when
      var actual = holdingMovedExchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.HOLDING_MOVE_COMPLETED);
      assertThat(actual.holdingMove()).isEqualTo(new HoldingMove(SOME_HOLDING_MOVE_REFERENCE, 1, SOME_MOVED_AMOUNT,
        SOME_REFUND_FEE_ESTIMATE, TransferState.COMPLETED, SOME_HOLDING_MOVE_HASH, SOME_HOLDING_MOVE_NETWORK_FEE));
    }

    @Test
    void shouldFailTheMoveOnAFailedResult() {
      // when
      var actual = holdingMoveRefusedExchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.HOLDING_MOVE_FAILED);
      assertThat(actual.holdingMove()).extracting(HoldingMove::state).isEqualTo(TransferState.FAILED);
      assertThat(actual.isDelayed()).isTrue();
    }

    @Test
    void shouldApplyALateCompletedMoveAfterTheTimeout() {
      // given
      var timedOut = holdingMoveTimedOutExchange();

      // when
      var actual = new ExchangeStateUpdater().apply(timedOut, timedOut.holdingMoveResultSteps(COMPLETED_HOLDING_MOVE,
        SOME_HOLDING_MOVE_CLOCK)).getLast().exchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.HOLDING_MOVE_COMPLETED);
    }

    @Test
    void shouldOnlyRecordALateFailedMoveAfterTheTimeout() {
      // given
      var timedOut = holdingMoveTimedOutExchange();

      // when
      var actual = new ExchangeStateUpdater().apply(timedOut, timedOut.holdingMoveResultSteps(FAILED_HOLDING_MOVE,
        SOME_HOLDING_MOVE_CLOCK)).getLast().exchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.HOLDING_MOVE_FAILED);
      assertThat(actual.holdingMove()).extracting(HoldingMove::state).isEqualTo(TransferState.FAILED);
    }

    @Test
    void shouldTakeNoStepForAMoveAlreadyReported() {
      // when
      var actual = holdingMovedExchange().holdingMoveResultSteps(FAILED_HOLDING_MOVE, SOME_HOLDING_MOVE_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldStopForAnOperatorWhenTheMoveCannotBeRequested() {
      // when
      var actual = holdingMoveUnrequestedExchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.HOLDING_MOVE_FAILED);
      assertThat(actual.holdingMove()).isNull();
      assertThat(actual.isDelayed()).isTrue();
    }

    @Test
    void shouldCompleteTheHoldingPostingWhenRecorded() {
      // when
      var actual = holdingPostedExchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.HOLDING_POSTING_COMPLETED);
    }

    @Test
    void shouldFailTheHoldingPostingWhenRefused() {
      // given
      var posting = holdingPostingExchange();

      // when
      var actual = new ExchangeStateUpdater().apply(posting, posting.holdingPostingSteps(PostingOutcome.REFUSED,
        SOME_HOLDING_MOVE_CLOCK)).getLast().exchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.HOLDING_POSTING_FAILED);
      assertThat(actual.isDelayed()).isFalse();
    }

    @Test
    void shouldCompleteAHoldingPostingRecordedAfterItsTimeout() {
      // given
      var failed = holdingPostingFailedExchange();

      // when
      var actual = failed.holdingPostingSteps(PostingOutcome.POSTED, SOME_HOLDING_MOVE_CLOCK);

      // then
      assertThat(actual).hasSize(1);
      assertThat(actual.getFirst().apply(failed).exchange().getCurrentState())
        .isEqualTo(Exchange.Stage.HOLDING_POSTING_COMPLETED);
    }

    @Test
    void shouldTakeNoStepForAHoldingPostingResultOnceTheClaimStarted() {
      // when
      var actual = holdingRefundingExchange().holdingPostingSteps(PostingOutcome.POSTED, SOME_HOLDING_MOVE_CLOCK);

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldWantARefundAddressInEveryHoldingStageButAFailedMove() {
      // given
      var wanting = List.of(refundAddressMissingExchange(), holdingMovingExchange(), holdingMovedExchange(),
        holdingPostingExchange(), holdingPostedExchange(), holdingPostingFailedExchange());
      var notWanting = List.of(holdingMoveTimedOutExchange(), holdingMoveUnrequestedExchange(),
        holdingRefundingExchange(), holdingClaimedExchange());

      // when
      var actualWanting = wanting.stream().map(Exchange::awaitsRefundAddress).toList();
      var actualNotWanting = notWanting.stream().map(Exchange::awaitsRefundAddress).toList();

      // then
      assertThat(actualWanting).containsOnly(true);
      assertThat(actualNotWanting).containsOnly(false);
    }

    @Test
    void shouldLeaveTheRefundUndecidedOnceAnAddressIsGivenAfterThePosting() {
      // when
      var actual = holdingClaimedExchange().isRefundDecided();

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldKeepTheRefundDecidedWhileTheMoveIsInFlight() {
      // given
      var exchange = holdingMovingExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY)
        .exchange();

      // when
      var actual = exchange.isRefundDecided();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldRefundTheAmountMovedLessTheFeeFromTheHoldingWallet() {
      // given
      var claimed = holdingClaimedExchange();

      // when
      var actual = new ExchangeStateUpdater().apply(claimed, claimed.refundSteps(SOME_REFUND_REASON,
        SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_REFUND_CLOCK));

      // then
      var refunding = actual.getLast().exchange();
      assertThat(refunding.getCurrentState()).isEqualTo(Exchange.Stage.HOLDING_REFUND_TRIGGERED);
      assertThat(refunding.status()).isEqualTo(Exchange.Status.REFUND_PENDING);
      assertThat(actual.stream().map(ExchangeChangeResult::event).toList()).containsExactly(null,
        new RefundRequested(SOME_EXCHANGE_ID, SOME_HOLDING_REFUND_REFERENCE, SOME_HOLDING_REFUNDED_AMOUNT,
          SOME_REFUND_ADDRESS, true));
    }

    @Test
    void shouldRefundTheAmountReceivedFromTheDepositAddressAfterAFailedMove() {
      // given
      var failed = holdingMoveRefusedExchange().toBuilder().refundAddress(SOME_REFUND_ADDRESS).build();

      // when
      var actual = new ExchangeStateUpdater().apply(failed, failed.refundSteps(SOME_REFUND_REASON,
        SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_REFUND_CLOCK));

      // then
      var refunding = actual.getLast().exchange();
      assertThat(refunding.getCurrentState()).isEqualTo(Exchange.Stage.REFUND_TRIGGERED);
      assertThat(actual.getLast().event()).isEqualTo(new RefundRequested(SOME_EXCHANGE_ID, SOME_REFUND_REFERENCE,
        SOME_REFUNDED_AMOUNT, SOME_REFUND_ADDRESS, false));
    }

    @Test
    void shouldStillRefundFromTheHoldingWalletAfterACompletedMove() {
      // when
      var actual = holdingClaimedExchange().refundStage();

      // then
      assertThat(actual).isEqualTo(Exchange.Stage.HOLDING_REFUND_TRIGGERED);
    }

    @Test
    void shouldNotRefundAnAmountMovedNoLargerThanTheFee() {
      // when
      var actual = holdingClaimedExchange().canRefund(SOME_MOVED_AMOUNT);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldPostTheRefundAgainstTheAmountMovedFromTheHoldingWallet() {
      // given
      var refunded = new ExchangeStateUpdater().apply(holdingRefundingExchange(),
        holdingRefundingExchange().refundResultSteps(COMPLETED_REFUND, SOME_HOLDING_REFUND_CLOCK)).getLast()
        .exchange();

      // when
      var actual = refunded.requestRefundPosting(SOME_HOLDING_REFUND_CLOCK);

      // then
      assertThat(refunded.status()).isEqualTo(Exchange.Status.REFUNDED);
      assertThat(actual.event()).isEqualTo(new RefundPostingRequested(SOME_EXCHANGE_ID, SOME_REFUND_POSTING_REFERENCE,
        SOME_MOVED_AMOUNT, SOME_HOLDING_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_NETWORK_FEE, true));
    }

    @Test
    void shouldStartTheCooldownOnceTheMoveIsPostedOrNothingCouldBeMoved() {
      // given
      var finished = List.of(holdingPostedExchange(), holdingPostingFailedExchange(),
        refundAddressMissingExchange().stopRefundUnavailable(SOME_REFUND_REASON, SOME_HOLDING_MOVE_CLOCK).exchange());

      // when
      var actual = finished.stream().map(exchange -> exchange.startCooldown(SOME_ADDRESS_COOLDOWN,
        SOME_LATE_DEPOSIT_WINDOW, SOME_COOLDOWN_START_CLOCK).exchange().depositAddressCooldown()).toList();

      // then
      assertThat(actual).doesNotContainNull();
    }

    @Test
    void shouldReleaseTheAddressWhileTheClaimFromTheHoldingWalletIsUnderWay() {
      // given
      var cooling = holdingPostedExchange().startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW,
        SOME_COOLDOWN_START_CLOCK).exchange();
      var claimed = cooling.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange()
        .decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE).exchange();
      var refunding = new ExchangeStateUpdater().apply(claimed, claimed.refundSteps(SOME_REFUND_REASON,
        SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_REFUND_CLOCK)).getLast().exchange();
      var atTheEnd = Clock.fixed(Objects.requireNonNull(cooling.depositAddressCooldown()).endsAt(), ZoneOffset.UTC);

      // when
      var actual = refunding.releaseAddress(atTheEnd);

      // then
      assertThat(actual.exchange().getCurrentState()).isEqualTo(Exchange.Stage.HOLDING_REFUND_TRIGGERED);
      assertThat(actual.event()).isEqualTo(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldKeepTheAddressWhileTheClaimFromTheHoldingWalletIsUnderWay() {
      // given
      var cooling = holdingPostedExchange().startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW,
        SOME_COOLDOWN_START_CLOCK).exchange();
      var claimed = cooling.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange()
        .decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE).exchange();
      var refunding = new ExchangeStateUpdater().apply(claimed, claimed.refundSteps(SOME_REFUND_REASON,
        SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_REFUND_CLOCK)).getLast().exchange();

      // when
      var actual = refunding.holdAddress(SOME_KEEPING_TRANSFER_ID, SOME_HOLDING_REFUND_CLOCK).exchange();

      // then
      assertThat(actual.depositAddressCooldown()).extracting(DepositAddressCooldown::isHeld).isEqualTo(true);
    }

    @Test
    void shouldRefundFromTheHoldingWalletOnceTheAddressIsReleased() {
      // given
      var cooling = holdingPostedExchange().startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW,
        SOME_COOLDOWN_START_CLOCK).exchange();
      var atTheEnd = Clock.fixed(Objects.requireNonNull(cooling.depositAddressCooldown()).endsAt(), ZoneOffset.UTC);
      var released = cooling.releaseAddress(atTheEnd).exchange();
      var claimed = released.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange()
        .decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE).exchange();
      var refunding = new ExchangeStateUpdater().apply(claimed, claimed.refundSteps(SOME_REFUND_REASON,
        SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_REFUND_CLOCK)).getLast().exchange();
      var refunded = new ExchangeStateUpdater().apply(refunding, refunding.refundResultSteps(COMPLETED_REFUND,
        SOME_HOLDING_REFUND_CLOCK)).getLast().exchange();

      // when
      var actual = refunded.requestRefundPosting(SOME_HOLDING_REFUND_CLOCK).exchange();

      // then
      assertThat(actual.getCurrentState()).isEqualTo(Exchange.Stage.REFUND_POSTING_TRIGGERED);
      assertThat(actual.depositAddressCooldown()).extracting(DepositAddressCooldown::isReleased).isEqualTo(true);
    }

    @Test
    void shouldLetAnOperatorSetAnAddressWhileAFailedMoveWaitsForAnOperator() {
      // given
      var failedMoves = List.of(holdingMoveTimedOutExchange(), holdingMoveUnrequestedExchange(),
        holdingMoveRefusedExchange());

      // when
      var actual = failedMoves.stream().map(Exchange::refundAddressSettable).toList();

      // then
      assertThat(actual).containsExactly(true, true, true);
    }

    @Test
    void shouldTellTheWorkflowOfAnOperatorsAddressAfterAFailedMove() {
      // given
      var failed = holdingMoveRefusedExchange();

      // when
      var actual = failed.setRefundAddress(SOME_REFUND_ADDRESS_ORDER);

      // then
      assertThat(actual.event()).isEqualTo(new RefundAddressGiven(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldNotLetAnOperatorReplaceAnAddressOnFileAfterAFailedMove() {
      // given
      var failed = holdingMoveRefusedExchange().toBuilder().refundAddress(SOME_REFUND_ADDRESS).build();

      // when
      var actual = failed.refundAddressSettable();

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldStillRefuseAGuestsAddressAfterAFailedMove() {
      // given
      var failed = holdingMoveRefusedExchange();

      // when / then
      assertThatThrownBy(() -> failed.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY))
        .isInstanceOf(RefundAddressNotWantedException.class);
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"HOLDING_MOVE_TRIGGERED", "HOLDING_MOVE_COMPLETED",
      "HOLDING_POSTING_TRIGGERED", "HOLDING_POSTING_COMPLETED", "HOLDING_POSTING_FAILED"})
    void shouldTellTheWorkflowOfAnOperatorsAddressInEachHoldingStageWantingOne(Exchange.Stage stage) {
      // given
      var exchange = TransitionTests.inStage(stage);

      // when
      var actual = exchange.setRefundAddress(SOME_REFUND_ADDRESS_ORDER);

      // then
      assertThat(actual.event()).isEqualTo(new RefundAddressGiven(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldLetAnOperatorSetAnAddressAfterTheMove() {
      // when
      var actual = holdingPostedExchange().refundAddressSettable();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNotLetAnOperatorSetAnAddressOnceTheClaimIsRefunding() {
      // when
      var actual = holdingRefundingExchange().refundAddressSettable();

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldRecordEachStageOfTheMoveAndTheClaimInOrder() {
      // given
      var claimed = holdingClaimedExchange();
      var refunding = new ExchangeStateUpdater().apply(claimed, claimed.refundSteps(SOME_REFUND_REASON,
        SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_REFUND_CLOCK)).getLast().exchange();

      // when
      var actual = refunding.stageHistory().stream().map(StageHistory::stage)
        .dropWhile(stage -> stage != Exchange.Stage.REFUND_ADDRESS_MISSING).toList();

      // then
      assertThat(actual).containsExactly(Exchange.Stage.REFUND_ADDRESS_MISSING, Exchange.Stage.HOLDING_MOVE_TRIGGERED,
        Exchange.Stage.HOLDING_MOVE_COMPLETED, Exchange.Stage.HOLDING_POSTING_TRIGGERED,
        Exchange.Stage.HOLDING_POSTING_COMPLETED, Exchange.Stage.HOLDING_REFUND_TRIGGERED);
    }
  }

  @Nested
  class TransfersTests {

    @Test
    void shouldListNoTransferBeforeTheSweep() {
      // given
      var exchange = createdExchange();

      // when
      var actual = exchange.transfers();

      // then
      assertThat(actual).isEmpty();
    }

    @Test
    void shouldListASweepInFlightWithNothingReported() {
      // given
      var exchange = sweepingExchange();

      // when
      var actual = exchange.transfers();

      // then
      assertThat(actual).containsExactly(new ExchangeTransfer(TransferKind.SWEEP, SOME_SWEEP_REFERENCE,
        SOME_SWEPT_AMOUNT, null, SOME_FUNDING_ADDRESS, TransferState.REQUESTED, null, null, null, null, null));
    }

    @Test
    void shouldListTheSweepThenThePayoutOfAPaidOutExchange() {
      // given
      var exchange = paidOutExchange();

      // when
      var actual = exchange.transfers();

      // then
      assertThat(actual).containsExactly(
        new ExchangeTransfer(TransferKind.SWEEP, SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT, null, SOME_FUNDING_ADDRESS,
          TransferState.COMPLETED, SOME_SWEEP_HASH, SOME_SWEEP_FEE, null, null, null),
        new ExchangeTransfer(TransferKind.PAYOUT, SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT, null,
          SOME_RECIPIENT_ADDRESS, TransferState.COMPLETED, SOME_PAYOUT_HASH, SOME_PAYOUT_FEE,
          SOME_BINANCE_WITHDRAWAL_ID, SOME_PAID_OUT, null));
    }

    @Test
    void shouldListAFailedPayoutWithItsReason() {
      // given
      var exchange = payoutRefusedExchange();

      // when
      var actual = exchange.transfers();

      // then
      assertThat(actual).containsExactly(
        new ExchangeTransfer(TransferKind.SWEEP, SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT, null, SOME_FUNDING_ADDRESS,
          TransferState.COMPLETED, SOME_SWEEP_HASH, SOME_SWEEP_FEE, null, null, null),
        new ExchangeTransfer(TransferKind.PAYOUT, SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT, null,
          SOME_RECIPIENT_ADDRESS, TransferState.FAILED, null, null, null, null, SOME_PAYOUT_FAILURE));
    }

    @Test
    void shouldListARefundToTheRefundAddress() {
      // given
      var exchange = refundedExchange();

      // when
      var actual = exchange.transfers();

      // then
      assertThat(actual).containsExactly(new ExchangeTransfer(TransferKind.REFUND, SOME_REFUND_REFERENCE,
        SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS, TransferState.COMPLETED,
        SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE, null, null, null));
    }

    @Test
    void shouldListTheMoveToTheHoldingWalletThenTheRefundFromIt() {
      // given
      var exchange = holdingRefundingExchange();

      // when
      var actual = exchange.transfers();

      // then
      assertThat(actual).containsExactly(
        new ExchangeTransfer(TransferKind.HOLDING_MOVE, SOME_HOLDING_MOVE_REFERENCE, SOME_MOVED_AMOUNT,
          SOME_REFUND_FEE_ESTIMATE, null, TransferState.COMPLETED, SOME_HOLDING_MOVE_HASH,
          SOME_HOLDING_MOVE_NETWORK_FEE, null, null, null),
        new ExchangeTransfer(TransferKind.REFUND_FROM_HOLDING, SOME_HOLDING_REFUND_REFERENCE,
          SOME_HOLDING_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS, TransferState.REQUESTED, null,
          null, null, null, null));
    }
  }

  @Nested
  class WhenARefundAddressIsGivenAfterTheMove {

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"HOLDING_MOVE_TRIGGERED", "HOLDING_MOVE_COMPLETED",
      "HOLDING_POSTING_TRIGGERED", "HOLDING_POSTING_COMPLETED", "HOLDING_POSTING_FAILED"})
    void shouldHoldAGuestsAddressAndTellTheWorkflowNothing(Exchange.Stage stage) {
      // given
      var exchange = TransitionTests.inStage(stage);

      // when
      var actual = exchange.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).isEqualTo(new ExchangeChangeResult(exchange.toBuilder().heldRefundAddress(SOME_REFUND_ADDRESS)
        .refundAddressKey(SOME_REFUND_ADDRESS_KEY).build(), null));
    }

    @Test
    void shouldNotHoldAnAddressGivenBeforeTheMove() {
      // given
      var exchange = refundAddressMissingExchange();

      // when
      var actual = exchange.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).isEqualTo(new ExchangeChangeResult(exchange.toBuilder().refundAddress(SOME_REFUND_ADDRESS)
        .refundAddressKey(SOME_REFUND_ADDRESS_KEY).build(), new RefundAddressGiven(SOME_EXCHANGE_ID)));
    }

    @Test
    void shouldWantNoOtherAddressWhileOneIsHeld() {
      // when
      var actual = holdingHeldExchange().awaitsRefundAddress();

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldRefuseAnotherAddressWhileOneIsHeld() {
      // given
      var held = holdingHeldExchange();

      // when / then
      assertThatThrownBy(() -> held.giveRefundAddress(OTHER_REFUND_ADDRESS, OTHER_REFUND_ADDRESS_KEY))
        .isInstanceOf(RefundAddressNotWantedException.class);
    }

    @Test
    void shouldKnowTheHeldAddressGivenAgain() {
      // when
      var actual = holdingHeldExchange().refundAddressGivenWith(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldSayALateAddressIsHeld() {
      // when
      var actual = holdingHeldExchange().holdsALateRefundAddress();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNotTakeAReturnsHeldAddressForALateOne() {
      // when
      var actual = returnAddressHeldExchange().holdsALateRefundAddress();

      // then
      assertThat(actual).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"HOLDING_MOVE_TRIGGERED", "HOLDING_MOVE_COMPLETED",
      "HOLDING_POSTING_TRIGGERED", "HOLDING_POSTING_COMPLETED", "HOLDING_POSTING_FAILED"})
    void shouldTellTheWorkflowOfAnOperatorsAddressOverAHeldOne(Exchange.Stage stage) {
      // given
      var held = TransitionTests.inStage(stage).giveRefundAddress(OTHER_REFUND_ADDRESS, OTHER_REFUND_ADDRESS_KEY)
        .exchange();

      // when
      var actual = held.setRefundAddress(SOME_REFUND_ADDRESS_ORDER);

      // then
      assertThat(actual).isEqualTo(new ExchangeChangeResult(held.toBuilder()
        .refundAddress(SOME_REFUND_ADDRESS_ORDER.refundAddress()).refundAddressKey(null)
        .refundAddressOrders(List.of(SOME_REFUND_ADDRESS_ORDER)).heldRefundAddress(null).build(),
        new RefundAddressGiven(SOME_EXCHANGE_ID)));
    }
  }

  @Nested
  class WhenAHeldRefundAddressIsDecided {

    @Test
    void shouldMakeAReleasedAddressTheRefundAddressAndTellTheWorkflow() {
      // given
      var held = holdingHeldExchange();

      // when
      var actual = held.decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE);

      // then
      assertThat(actual).isEqualTo(new ExchangeChangeResult(held.toBuilder().refundAddress(SOME_REFUND_ADDRESS)
        .heldRefundAddress(null).heldRefundAddressOrders(List.of(SOME_HELD_ADDRESS_RELEASE)).build(),
        new RefundAddressGiven(SOME_EXCHANGE_ID)));
    }

    @Test
    void shouldDropARefusedAddressAndItsKeyAndTellTheWorkflowNothing() {
      // given
      var held = holdingHeldExchange();

      // when
      var actual = held.decideHeldRefundAddress(SOME_HELD_ADDRESS_REFUSAL);

      // then
      assertThat(actual).isEqualTo(new ExchangeChangeResult(held.toBuilder().heldRefundAddress(null)
        .refundAddressKey(null).heldRefundAddressOrders(List.of(SOME_HELD_ADDRESS_REFUSAL)).build(), null));
    }

    @Test
    void shouldWantARefundAddressAgainAfterARefusal() {
      // when
      var actual = holdingRefusedExchange().awaitsRefundAddress();

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldHoldTheSameAddressAgainAfterARefusal() {
      // given
      var refused = holdingRefusedExchange();

      // when
      var actual = refused.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).isEqualTo(new ExchangeChangeResult(refused.toBuilder().heldRefundAddress(SOME_REFUND_ADDRESS)
        .refundAddressKey(SOME_REFUND_ADDRESS_KEY).build(), null));
    }

    @Test
    void shouldTellTheWorkflowOfAReleaseWhileTheMoveIsInFlight() {
      // given
      var held = holdingMovingExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();

      // when
      var actual = held.decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE);

      // then
      assertThat(actual.event()).isEqualTo(new RefundAddressGiven(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldRefuseADecisionOnAnotherAddress() {
      // given
      var held = holdingHeldExchange();
      var order = new HeldRefundAddressOrder(SOME_HELD_ADDRESS_KEY, HeldRefundAddressOutcome.RELEASE,
        OTHER_REFUND_ADDRESS, SOME_HELD_ADDRESS_REASON);

      // when / then
      assertThatThrownBy(() -> held.decideHeldRefundAddress(order))
        .isInstanceOf(HeldRefundAddressNotOpenException.class)
        .hasMessage("Exchange %s holds no such Refund Address for an operator's decision", SOME_EXCHANGE_ID);
    }

    @ParameterizedTest
    @EnumSource(Exchange.Stage.class)
    void shouldRefuseADecisionWithNoAddressHeld(Exchange.Stage stage) {
      // given
      var exchange = TransitionTests.inStage(stage);

      // when / then
      assertThatThrownBy(() -> exchange.decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE))
        .isInstanceOf(HeldRefundAddressNotOpenException.class);
    }

    @Test
    void shouldReleaseAnAddressHeldWhileAFailedMoveWaitsForAnOperatorAndTellTheWorkflow() {
      // given
      var held = holdingMoveTimedOutExchange().toBuilder().heldRefundAddress(SOME_REFUND_ADDRESS)
        .refundAddressKey(SOME_REFUND_ADDRESS_KEY).build();

      // when
      var actual = held.decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE);

      // then
      assertThat(actual).isEqualTo(new ExchangeChangeResult(held.toBuilder().refundAddress(SOME_REFUND_ADDRESS)
        .heldRefundAddress(null).heldRefundAddressOrders(List.of(SOME_HELD_ADDRESS_RELEASE)).build(),
        new RefundAddressGiven(SOME_EXCHANGE_ID)));
    }

    @Test
    void shouldDropAnAddressRefusedWhileAFailedMoveWaitsForAnOperator() {
      // given
      var held = holdingMoveRefusedExchange().toBuilder().heldRefundAddress(SOME_REFUND_ADDRESS)
        .refundAddressKey(SOME_REFUND_ADDRESS_KEY).build();

      // when
      var actual = held.decideHeldRefundAddress(SOME_HELD_ADDRESS_REFUSAL);

      // then
      assertThat(actual).isEqualTo(new ExchangeChangeResult(held.toBuilder().heldRefundAddress(null)
        .refundAddressKey(null).heldRefundAddressOrders(List.of(SOME_HELD_ADDRESS_REFUSAL)).build(), null));
    }

    @Test
    void shouldLeaveAReturnsHeldAddressToTheReturnOrder() {
      // given
      var held = returnAddressHeldExchange();
      var order = new HeldRefundAddressOrder(SOME_HELD_ADDRESS_KEY, HeldRefundAddressOutcome.RELEASE,
        SOME_HELD_REFUND_ADDRESS, SOME_HELD_ADDRESS_REASON);

      // when / then
      assertThatThrownBy(() -> held.decideHeldRefundAddress(order))
        .isInstanceOf(HeldRefundAddressNotOpenException.class);
    }

    @Test
    void shouldKnowADecisionMadeWithTheSameKey() {
      // when
      var actual = holdingClaimedExchange().heldRefundAddressDecidedWith(SOME_HELD_ADDRESS_RELEASE);

      // then
      assertThat(actual).isTrue();
    }

    @Test
    void shouldNotTakeANewKeyForAReplay() {
      // when
      var actual = holdingClaimedExchange().heldRefundAddressDecidedWith(SOME_HELD_ADDRESS_REFUSAL);

      // then
      assertThat(actual).isFalse();
    }

    @Test
    void shouldRefuseAKeyReusedForAnotherDecision() {
      // given
      var claimed = holdingClaimedExchange();
      var order = new HeldRefundAddressOrder(SOME_HELD_ADDRESS_KEY, HeldRefundAddressOutcome.REFUSE,
        SOME_REFUND_ADDRESS, SOME_HELD_ADDRESS_REASON);

      // when / then
      assertThatThrownBy(() -> claimed.heldRefundAddressDecidedWith(order))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different decision on a held Refund Address",
          SOME_HELD_ADDRESS_KEY);
    }
  }
}
