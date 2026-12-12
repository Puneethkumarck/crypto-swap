package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.DRIFTED_RECEIVE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.OTHER_APPROVAL_KEY;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_ANSWER_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_KEY;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_DEADLINE_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.approvedExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.declinedExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.timedOutApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.PART_FILLED_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SHORTFALL_REASON;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SHORT_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SELL_BACK_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SHORTFALL;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SURPLUS_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.UNFILLED_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.convertedReturnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.payoutRefusedWithoutRefundAddressExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackEntered;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackOrderedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPosted;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackSettled;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellingBackExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallOrigin;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallPendingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallSettled;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.soldBackSettled;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingReference;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_ADDRESS_COOLDOWN;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_START_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_KEEPING_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.addressKeptExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.expiredCoolingExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.releasedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DROP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.droppedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.NEW_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXPIRY_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.SOME_COOLDOWN_REFUND_FEE;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownRefundScreeningReference;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownScreeningReference;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.sameAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withClosedConfirmingExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withConfirmingExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withPostedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withRefundScreeningCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withRefundedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withReopenedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withReopenedExtraDepositPosted;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreenedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreeningCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withWaitingCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.COMPLETED_HOLDING_MOVE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.FAILED_HOLDING_MOVE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_RELEASE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_DELAY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_MOVED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingClaimedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMovedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMovingExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.partConvertedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.FAILED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.convertedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOut;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payingOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutEntered;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.COMPLETED_RETURN;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_REFUND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURNED;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_FEE;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_LEFTOVER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.holdingMoveFailedWithAddressExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.orderFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.orderFailedWithoutRefundAddressExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.ordered;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.retried;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.retryOrder;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.retrySteps;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnOrderedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returningExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.sweepPostingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.sweepRefusedWithoutRefundAddressExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnPostingReference;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnReference;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.FAILED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundEntered;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingReference;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundUnavailableExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refunded;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.screenedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SECOND_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_DECISION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_DECISION_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningDecided;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningEntered;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningStoppedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.retriedAt;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.returnScreeningEntered;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.returnScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.returnScreeningStoppedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedRefundFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedReturnFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedReturnTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedReturningExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewRefusedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewReleasedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIMEOUT;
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
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.creditFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.creditedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.creditingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepEntered;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.swept;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweptExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_SECOND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_VENUE_ORDER_CAP;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_VENUE_ORDER_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.secondOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPostingReference;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderRequested;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderSettled;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.extraDepositDropLoss;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import com.cryptoswap.exchange.domain.exceptions.ApprovalNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeAlreadyExistsException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeStateMachineException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import com.cryptoswap.exchange.domain.exchange.model.core.LaterDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.Recovery;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundFeeQuote;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningStart;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackPostingEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackSettlement;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueCreditTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderCap;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderTimeout;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffDue;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeCommandHandlerTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private EventPublisher<StateChangedEvent> eventPublisher;

  private ExchangeCommandHandler handler;

  @Nested
  class WhenCreating {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeAndPublishItsCreation() {
      // given
      var change = Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, SOME_CLOCK);
      given(exchanges.save(argThatIsEqualIgnoringTimestampsAnd(change.exchange(), "id")))
        .willAnswer(invocation -> invocation.getArgument(0));

      // when
      handler.create(NEW_EXCHANGE);

      // then
      then(exchanges).should().save(argThatIsEqualIgnoringTimestampsAnd(change.exchange(), "id"));
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldPublishNothingWhenTheExchangeIsAlreadyRecorded() {
      // given
      var change = Exchange.createNew(NEW_EXCHANGE, SOME_DEPOSIT_WINDOW, SOME_CLOCK);
      var duplicate = ExchangeAlreadyExistsException.of(SOME_EXCHANGE_ID, new IllegalStateException("duplicate"));
      given(exchanges.save(argThatIsEqualIgnoringTimestampsAnd(change.exchange(), "id"))).willThrow(duplicate);

      // when / then
      assertThatThrownBy(() -> handler.create(NEW_EXCHANGE))
        .isSameAs(duplicate);
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenRecordingADeposit {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_DEPOSIT_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeInConfirmingAndPublishItsStatus() {
      // given
      var created = createdExchange();
      var change = depositSeen(created, seenDeposit(0), REQUIRED_CONFIRMATIONS).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(0));

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldSaveOnceAndPublishEachChangeInOrderWhenConfirmedAtFirstSight() {
      // given
      var created = createdExchange();
      var changes = depositSeen(created, seenDeposit(2), REQUIRED_CONFIRMATIONS);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      then(exchanges).should().save(changes.getLast().exchange());
      then(eventPublisher).should(inOrder).publish(changes.getFirst().event());
      then(eventPublisher).should(inOrder).publish(changes.getLast().event());
    }

    @Test
    void shouldReportTheDepositConfirmed() {
      // given
      var confirming = confirmingExchange();
      var change = depositSeen(confirming, seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
    }

    @Test
    void shouldWriteNothingWhenTheSameDepositIsRecordedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(1));

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillReportAConfirmedDepositWhenNothingChanges() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmedExchange()));

      // when
      var actual = handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
    }

    @Test
    void shouldSaveAnExtraDepositAndPublishItsSignalAndTheVerifyingStatus() {
      // given
      var created = createdExchange();
      var changes = depositSeen(created, wrongAssetSeen(0), REQUIRED_CONFIRMATIONS);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, wrongAssetSeen(0));

      // then
      then(exchanges).should().save(changes.getLast().exchange());
      then(eventPublisher).should(inOrder).publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
      then(eventPublisher).should(inOrder).publish(new ExchangeStatusChanged(SOME_EXCHANGE_ID,
        Exchange.Status.VERIFYING, SOME_DEPOSIT_TIME));
    }

    @Test
    void shouldStillReportWaitingForAnExtraDeposit() {
      // given
      var created = createdExchange();
      var changes = depositSeen(created, wrongAssetSeen(0), REQUIRED_CONFIRMATIONS);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      var actual = handler.recordDeposit(SOME_EXCHANGE_ID, wrongAssetSeen(0));

      // then
      assertThat(actual).isEqualTo(DepositProgress.WAITING);
    }

    @Test
    void shouldWriteNothingWhenTheSameExtraDepositIsRecordedAgain() {
      // given
      var opened = depositSeen(createdExchange(), wrongAssetSeen(0), REQUIRED_CONFIRMATIONS).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(opened));

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, wrongAssetSeen(0));

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldSayWhenNoExchangeHasTheId() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(0)))
        .isInstanceOf(ExchangeNotFoundException.class)
        .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheConfirmingDepositIsRecordedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmedExchange()));

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2));

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

  }

  @Nested
  class WhenRequestingPosting {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_POSTING_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeAndPublishTheDepositReceivedPosting() {
      // given
      var confirmed = confirmedExchange();
      var change = confirmed.requestPosting(SOME_POSTING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmed));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.requestPosting(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should()
        .publish(new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC)));
    }

    @Test
    void shouldSayWhatTheWorkflowWaitsFor() {
      // given
      var confirmed = confirmedExchange();
      var change = confirmed.requestPosting(SOME_POSTING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmed));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
    }

    @Test
    void shouldStillSayWhatTheWorkflowWaitsForOnceRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));

      // when
      var actual = handler.requestPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
    }

    @Test
    void shouldWriteNothingWhenThePostingWasAlreadyRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postedExchange()));

      // when
      handler.requestPosting(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseToRequestThePostingBeforeTheDepositIsConfirmed() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

      // when / then
      assertThatThrownBy(() -> handler.requestPosting(SOME_EXCHANGE_ID))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange %s cannot move from DEPOSIT_CONFIRMING to DEPOSIT_POSTING_TRIGGERED"
          .formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenApplyingThePostingResult {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_POSTING_CLOCK);
    }

    @Test
    void shouldSaveTheCompletedPostingWhenPosted() {
      // given
      var posting = postingExchange();
      var change = posted(posting, PostingOutcome.POSTED).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyPosting(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.POSTED);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedPostingAndReportThatAnOperatorIsAwaitedWhenRefused(CapturedOutput output) {
      // given
      var posting = postingExchange();
      var change = posted(posting, PostingOutcome.REFUSED).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyPosting(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.REFUSED);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(change.exchange().getCurrentState()).isEqualTo(Exchange.Stage.DEPOSIT_POSTING_FAILED);
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Deposit Posting refused, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldApplyAPostedResultThatArrivesAfterTheTimeout() {
      // given
      var failed = postingFailedExchange();
      var change = posted(failed, PostingOutcome.POSTED).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(failed));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyPosting(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.POSTED);

      // then
      then(exchanges).should().save(change.exchange());
    }

    @ParameterizedTest
    @EnumSource(PostingOutcome.class)
    void shouldWriteNothingWhenTheResultWasAlreadyApplied(PostingOutcome outcome) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postedExchange()));

      // when
      handler.applyPosting(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, outcome);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenThePostingTimesOut {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_POSTING_CLOCK);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedPostingAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var posting = postingExchange();
      var change = posting.failPosting(SOME_POSTING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.postingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Deposit Posting timed out, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldWriteNothingWhenAResultWasAppliedFirst() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postedExchange()));

      // when
      handler.postingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheFailureWasAlreadyRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postingFailedExchange()));

      // when
      handler.postingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenRequestingScreening {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_SCREENING_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeAndPublishTheScreeningRequest() {
      // given
      var recorded = postedExchange();
      var change = recorded.requestScreening(SOME_SCREENING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(recorded));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.requestScreening(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldSayWhatTheWorkflowWaitsFor() {
      // given
      var recorded = postedExchange();
      var change = recorded.requestScreening(SOME_SCREENING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(recorded));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestScreening(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_SCREENING_REFERENCE, SOME_SCREENING_TIMEOUT));
    }

    @Test
    void shouldWriteNothingWhenScreeningWasAlreadyRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screeningExchange()));

      // when
      handler.requestScreening(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillSayWhatTheWorkflowWaitsForOnceRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));

      // when
      var actual = handler.requestScreening(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_SCREENING_REFERENCE, SOME_SCREENING_TIMEOUT));
    }

    @Test
    void shouldRefuseToRequestScreeningBeforeTheDepositIsRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postingExchange()));

      // when / then
      assertThatThrownBy(() -> handler.requestScreening(SOME_EXCHANGE_ID))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange %s cannot move from DEPOSIT_POSTING_TRIGGERED to DEPOSIT_SCREENING_TRIGGERED"
          .formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenApplyingScreening {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_SCREENING_CLOCK);
    }

    @Test
    void shouldSaveOnceAndPublishVerifyingOnHold() {
      // given
      var screening = screeningExchange();
      var changes = screened(screening, ScreeningDecision.HOLD);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      handler.applyScreening(SOME_EXCHANGE_ID, ScreeningDecision.HOLD);

      // then
      then(exchanges).should().save(changes.getLast().exchange());
      then(eventPublisher).should(inOrder).publish(changes.getFirst().event());
      then(eventPublisher).should(inOrder).publish(changes.getLast().event());
    }

    @Test
    void shouldSaveTheCompletedScreeningOnProceed() {
      // given
      var screening = screeningExchange();
      var change = screened(screening, ScreeningDecision.PROCEED).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyScreening(SOME_EXCHANGE_ID, ScreeningDecision.PROCEED);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldApplyADecisionThatArrivesAfterTheTimeout() {
      // given
      var failed = screeningFailedExchange();
      var changes = screened(failed, ScreeningDecision.HOLD);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(failed));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      handler.applyScreening(SOME_EXCHANGE_ID, ScreeningDecision.HOLD);

      // then
      then(exchanges).should().save(changes.getLast().exchange());
    }

    @Test
    void shouldWriteNothingWhenTheDecisionWasAlreadyApplied() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));

      // when
      handler.applyScreening(SOME_EXCHANGE_ID, ScreeningDecision.HOLD);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenScreeningTimesOut {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_SCREENING_CLOCK);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedScreeningAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var screening = screeningExchange();
      var change = screening.failScreening(SOME_SCREENING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.screeningTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Deposit screening timed out, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"PROCEED", "HOLD"})
    void shouldWriteNothingWhenADecisionWasAppliedFirst(ScreeningDecision decision) {
      // given
      var decided = screened(screeningExchange(), decision).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(decided));

      // when
      handler.screeningTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheTimeoutWasAlreadyRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screeningFailedExchange()));

      // when
      handler.screeningTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenRequestingTheSweep {

    @BeforeEach
    void setUp() {
      handler = sweepHandler();
    }

    @Test
    void shouldSaveOnceAndPublishExchangingThenTheSweepRequest() {
      // given
      var screened = screenedExchange();
      var changes = sweepEntered(screened);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      handler.requestSweep(SOME_EXCHANGE_ID, SOME_FUNDING_ADDRESS);

      // then
      then(exchanges).should().save(changes.getLast().exchange());
      then(eventPublisher).should(inOrder).publish(changes.getFirst().event());
      then(eventPublisher).should(inOrder).publish(changes.getLast().event());
    }

    @Test
    void shouldSayWhatTheWorkflowWaitsFor() {
      // given
      var screened = screenedExchange();
      var changes = sweepEntered(screened);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      var actual = handler.requestSweep(SOME_EXCHANGE_ID, SOME_FUNDING_ADDRESS);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_SWEEP_REFERENCE, SOME_SWEEP_TIMEOUT));
    }

    @Test
    void shouldWriteNothingWhenTheSweepWasAlreadyRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepingExchange()));

      // when
      handler.requestSweep(SOME_EXCHANGE_ID, SOME_FUNDING_ADDRESS);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillSayWhatTheWorkflowWaitsForOnceRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweptExchange()));

      // when
      var actual = handler.requestSweep(SOME_EXCHANGE_ID, SOME_FUNDING_ADDRESS);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_SWEEP_REFERENCE, SOME_SWEEP_TIMEOUT));
    }

    @Test
    void shouldRefuseToRequestTheSweepBeforeScreeningCompleted() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screeningExchange()));

      // when / then
      assertThatThrownBy(() -> handler.requestSweep(SOME_EXCHANGE_ID, SOME_FUNDING_ADDRESS))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange %s cannot move from DEPOSIT_SCREENING_TRIGGERED to SWEEP_TRIGGERED"
          .formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenApplyingTheSweepResult {

    @BeforeEach
    void setUp() {
      handler = sweepHandler();
    }

    @Test
    void shouldSaveTheCompletedSweep() {
      // given
      var sweeping = sweepingExchange();
      var change = swept(sweeping, COMPLETED_SWEEP).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweeping));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applySweep(SOME_EXCHANGE_ID, COMPLETED_SWEEP);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedSweepAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var sweeping = sweepingExchange();
      var change = swept(sweeping, FAILED_SWEEP).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweeping));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applySweep(SOME_EXCHANGE_ID, FAILED_SWEEP);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Sweep failed, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldSaveAFailureReportedAfterTheTimeout() {
      // given
      var timedOut = sweepTimedOutExchange();
      var change = swept(timedOut, FAILED_SWEEP).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(timedOut));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applySweep(SOME_EXCHANGE_ID, FAILED_SWEEP);

      // then
      then(exchanges).should().save(change.exchange());
    }

    @Test
    void shouldWriteNothingWhenTheResultWasAlreadyApplied() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweptExchange()));

      // when
      handler.applySweep(SOME_EXCHANGE_ID, COMPLETED_SWEEP);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenTheSweepTimesOut {

    @BeforeEach
    void setUp() {
      handler = sweepHandler();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedSweepAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var sweeping = sweepingExchange();
      var change = sweeping.failSweep(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweeping));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.sweepTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Sweep timed out, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"SWEEP_COMPLETED", "SWEEP_FAILED"})
    void shouldWriteNothingOutsideTheRequestedSweep(Exchange.Stage stage) {
      // given
      var exchange = stage == Exchange.Stage.SWEEP_COMPLETED ? sweptExchange() : sweepTimedOutExchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));

      // when
      handler.sweepTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenTheSweepCannotBeRequested {

    private static final String CAUSE = "venue-service refused the funding address query with 400";

    @BeforeEach
    void setUp() {
      handler = sweepHandler();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopTheExchangeInExchangingAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var screened = screenedExchange();
      var change = screened.failSweepRequest(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.sweepUnrequested(SOME_EXCHANGE_ID, CAUSE);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Sweep could not be requested, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID
          + " cause=" + CAUSE);
    }

    @Test
    void shouldGiveNoWaitOnceStopped() {
      // given
      var screened = screenedExchange();
      var change = screened.failSweepRequest(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.sweepUnrequested(SOME_EXCHANGE_ID, CAUSE);

      // then
      assertThat(actual).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"SWEEP_TRIGGERED", "SWEEP_COMPLETED", "SWEEP_FAILED"})
    void shouldWriteNothingWhenTheSweepWasRequested(Exchange.Stage stage) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepRequestedExchange(stage)));

      // when
      handler.sweepUnrequested(SOME_EXCHANGE_ID, CAUSE);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"SWEEP_TRIGGERED", "SWEEP_COMPLETED", "SWEEP_FAILED"})
    void shouldGiveTheSweepsWaitWhenTheSweepWasRequested(Exchange.Stage stage) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepRequestedExchange(stage)));

      // when
      var actual = handler.sweepUnrequested(SOME_EXCHANGE_ID, CAUSE);

      // then
      assertThat(actual).contains(new ResultWait(SOME_SWEEP_REFERENCE, SOME_SWEEP_TIMEOUT));
    }

    @Test
    void shouldWriteNothingWhenAlreadyStopped() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepUnrequestedExchange()));

      // when
      handler.sweepUnrequested(SOME_EXCHANGE_ID, CAUSE);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldGiveNoWaitWhenAlreadyStopped() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepUnrequestedExchange()));

      // when
      var actual = handler.sweepUnrequested(SOME_EXCHANGE_ID, CAUSE);

      // then
      assertThat(actual).isEmpty();
    }

    private Exchange sweepRequestedExchange(Exchange.Stage stage) {
      return switch (stage) {
        case SWEEP_TRIGGERED -> sweepingExchange();
        case SWEEP_COMPLETED -> sweptExchange();
        default -> sweepTimedOutExchange();
      };
    }
  }

  @Nested
  class WhenRequestingTheVenueCredit {

    @BeforeEach
    void setUp() {
      handler = sweepHandler();
    }

    @Test
    void shouldSaveTheExchangeAndPublishTheWatchRequest() {
      // given
      var swept = sweptExchange();
      var change = swept.requestVenueCredit(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(swept));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.requestVenueCredit(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldSayWhatTheWorkflowWaitsFor() {
      // given
      var swept = sweptExchange();
      var change = swept.requestVenueCredit(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(swept));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestVenueCredit(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_VENUE_CREDIT_REFERENCE, SOME_VENUE_CREDIT_TIMEOUT));
    }

    @Test
    void shouldWriteNothingWhenTheCreditWasAlreadyRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(creditingExchange()));

      // when
      handler.requestVenueCredit(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenApplyingTheVenueCredit {

    @BeforeEach
    void setUp() {
      handler = sweepHandler();
    }

    @Test
    void shouldSaveTheCompletedCredit() {
      // given
      var crediting = creditingExchange();
      var change = crediting.venueCreditSteps(SOME_SWEEP_CLOCK).getFirst().apply(crediting);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(crediting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyVenueCredit(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
    }

    @Test
    void shouldApplyACreditReportedAfterTheTimeout() {
      // given
      var failed = creditFailedExchange();
      var change = failed.venueCreditSteps(SOME_SWEEP_CLOCK).getFirst().apply(failed);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(failed));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applyVenueCredit(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
    }

    @Test
    void shouldWriteNothingWhenTheCreditWasAlreadyApplied() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(creditedExchange()));

      // when
      handler.applyVenueCredit(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenTheVenueCreditTimesOut {

    @BeforeEach
    void setUp() {
      handler = sweepHandler();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedCreditAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var crediting = creditingExchange();
      var change = crediting.failVenueCredit(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(crediting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.venueCreditTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Venue credit timed out, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldWriteNothingOnceCredited() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(creditedExchange()));

      // when
      handler.venueCreditTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenRequestingTheSweepPosting {

    @BeforeEach
    void setUp() {
      handler = sweepHandler();
    }

    @Test
    void shouldSaveTheExchangeAndPublishTheSweepPosting() {
      // given
      var credited = creditedExchange();
      var change = credited.requestSweepPosting(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(credited));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.requestSweepPosting(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldSayWhatTheWorkflowWaitsFor() {
      // given
      var credited = creditedExchange();
      var change = credited.requestSweepPosting(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(credited));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestSweepPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_SWEEP_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
    }

    @Test
    void shouldWriteNothingWhenThePostingWasAlreadyRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepPostingExchange()));

      // when
      handler.requestSweepPosting(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenApplyingTheSweepPostingResult {

    @BeforeEach
    void setUp() {
      handler = sweepHandler();
    }

    @Test
    void shouldSaveTheCompletedSweepPostingWhenPosted() {
      // given
      var posting = sweepPostingExchange();
      var change = posting.sweepPostingSteps(PostingOutcome.POSTED, SOME_SWEEP_CLOCK).getFirst().apply(posting);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applySweepPosting(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);

      // then
      then(exchanges).should().save(change.exchange());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedSweepPostingAndReportThatAnOperatorIsAwaitedWhenRefused(CapturedOutput output) {
      // given
      var posting = sweepPostingExchange();
      var change = posting.refusePosting(SOME_SWEEP_POSTING_REFERENCE).exchange().failSweepPosting(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.applySweepPosting(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Sweep Posting refused, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @ParameterizedTest
    @EnumSource(PostingOutcome.class)
    void shouldWriteNothingWhenTheResultWasAlreadyApplied(PostingOutcome outcome) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepPostedExchange()));

      // when
      handler.applySweepPosting(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, outcome);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenTheSweepPostingTimesOut {

    @BeforeEach
    void setUp() {
      handler = sweepHandler();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSaveTheFailedSweepPostingAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
      // given
      var posting = sweepPostingExchange();
      var change = posting.failSweepPosting(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.sweepPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Sweep Posting timed out, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldWriteNothingOnceRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepPostedExchange()));

      // when
      handler.sweepPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  private ExchangeCommandHandler sweepHandler() {
    return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
      REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
      new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
      new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
      new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
      new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
      SOME_MARGIN, new ExchangeStateUpdater(),
      SOME_SWEEP_CLOCK);
  }

  @Nested
  class WhenADepositIsDropped {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_DROP_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeInWaitingAndPublishItsStatus() {
      // given
      var confirming = confirmingExchange();
      var change = confirming.returnToWaiting(SOME_DROP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
    }

    @Test
    void shouldReportTheExchangeWaiting() {
      // given
      var confirming = confirmingExchange();
      var change = confirming.returnToWaiting(SOME_DROP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(DepositProgress.WAITING);
    }

    @Test
    void shouldWriteNothingWhenTheDropIsAppliedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(droppedExchange()));

      // when
      var actual = handler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(DepositProgress.WAITING);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldForgetADroppedCandidateAndKeepConfirming(CapturedOutput output) {
      // given
      var confirming = confirmingExchange();
      var withCandidate = new ExchangeStateUpdater().apply(confirming, confirming.depositSteps(sameAssetSeen(0),
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK)).getLast().exchange();
      var expected = new ExchangeStateUpdater().apply(withCandidate, withCandidate.dropSteps(EXTRA_TRANSFER_ID,
        SOME_DROP_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(withCandidate));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      var actual = handler.dropDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMING);
      then(exchanges).should().save(expected);
      assertThat(output).contains("Transfer seen while the deposit confirmed dropped")
        .doesNotContain("the Exchange waits for a deposit again");
    }

    @Test
    void shouldDropTheRecordOfACandidateTheConfirmationTurnedIntoAnExtraDeposit() {
      // given
      var withRecord = withConfirmingExtraDeposit(confirmingExchange());
      var expected = new ExchangeStateUpdater().apply(withRecord, withRecord.dropExtraDepositSteps(EXTRA_TRANSFER_ID,
        SOME_DROP_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(withRecord));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      handler.dropDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      then(exchanges).should().save(expected);
      assertThat(expected.requireExtraDeposit(EXTRA_TRANSFER_ID).droppedAt()).isNotNull();
    }

    @Test
    void shouldWriteNothingForTheDropOfAnotherTransfer() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

      // when
      var actual = handler.dropDeposit(SOME_EXCHANGE_ID, OTHER_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMING);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldWriteNothingAndAlertAnOperatorWhenTheDepositHasItsConfirmations(CapturedOutput output) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postingExchange()));

      // when
      var actual = handler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
      assertThat(output.getAll()).containsPattern("ERROR .*Deposit dropped after its confirmations, nothing changed, "
        + "the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID + " transferId=" + SOME_TRANSFER_ID);
    }

    @Test
    void shouldSayWhenNoExchangeHasTheId() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID))
        .isInstanceOf(ExchangeNotFoundException.class);
    }
  }

  @Nested
  class WhenExpiring {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_EXPIRY_CLOCK);
    }

    @Test
    void shouldSaveTheExchangeInExpiredAndPublishItsStatus() {
      // given
      var created = createdExchange();
      var change = created.expire(SOME_EXPIRY_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.expire(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldAnswerWhenTheLateDepositWindowEnds() {
      // given
      var created = createdExchange();
      var change = created.expire(SOME_EXPIRY_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.expire(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SOME_LATE_DEPOSIT_DEADLINE);
    }

    @Test
    void shouldWriteNothingWhenAlreadyExpired() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(expiredExchange()));

      // when
      handler.expire(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStillAnswerWhenTheLateDepositWindowEndsWhenAlreadyExpired() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(expiredExchange()));

      // when
      var actual = handler.expire(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SOME_LATE_DEPOSIT_DEADLINE);
    }

    @Test
    void shouldWriteNothingOnceADepositIsRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

      // when
      handler.expire(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldSayWhenNoExchangeHasTheId() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.expire(SOME_EXCHANGE_ID))
        .isInstanceOf(ExchangeNotFoundException.class)
        .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class ConversionTests {

    @BeforeEach
    void setUp() {
      handler = handlerWithCap(SOME_VENUE_ORDER_CAP);
    }

    @Nested
    class WhenRequestingAnOrder {

      @Test
      void shouldSaveTheFirstOrderAndPublishItsRequest() {
        // given
        var posted = sweepPostedExchange();
        var change = venueOrderRequested(posted, 1).getFirst();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        handler.requestVenueOrder(SOME_EXCHANGE_ID, 1);

        // then
        then(exchanges).should().save(change.exchange());
        then(eventPublisher).should().publish(change.event());
      }

      @Test
      void shouldSayWhatTheWorkflowWaitsFor() {
        // given
        var posted = sweepPostedExchange();
        var change = venueOrderRequested(posted, 1).getFirst();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        var actual = handler.requestVenueOrder(SOME_EXCHANGE_ID, 1);

        // then
        assertThat(actual).isEqualTo(new ResultWait(FIRST_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT));
      }

      @Test
      void shouldSaveTheSecondOrderOnceWhenRunAgain() {
        // given
        var posted = firstOrderPostedExchange();
        var change = venueOrderRequested(posted, 2).getFirst();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted),
          Optional.of(change.exchange()));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());
        handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

        // when
        handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

        // then
        then(exchanges).should().save(change.exchange());
        then(eventPublisher).should().publish(change.event());
      }

      @Test
      void shouldAnswerTheSameWaitWhenTheSecondOrderIsRequestedAgain() {
        // given
        var posted = firstOrderPostedExchange();
        var change = venueOrderRequested(posted, 2).getFirst();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted),
          Optional.of(change.exchange()));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());
        handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

        // when
        var again = handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

        // then
        assertThat(again).isEqualTo(new ResultWait(SECOND_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT));
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldStopTheExchangeForAnOperatorPastTheCap(CapturedOutput output) {
        // given
        handler = handlerWithCap(new VenueOrderCap(1));
        var posted = firstOrderPostedExchange();
        var change = posted.stopAtVenueOrderCap(SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

        // then
        then(exchanges).should().save(change.exchange());
        assertThat(output.getAll()).containsPattern("ERROR .*Venue Order cap reached, the Exchange waits for an "
          + "operator exchangeId=" + SOME_EXCHANGE_ID + " cap=1 tradableRemainder=0.19 BTC");
      }

      @Test
      void shouldAnswerNoWaitPastTheCap() {
        // given
        handler = handlerWithCap(new VenueOrderCap(1));
        var posted = firstOrderPostedExchange();
        var change = posted.stopAtVenueOrderCap(SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        var actual = handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

        // then
        assertThat(actual).isNull();
      }

      @Test
      void shouldWriteNothingWhenTheCapStopIsRunAgain() {
        // given
        handler = handlerWithCap(new VenueOrderCap(1));
        var stopped = firstOrderPostedExchange().stopAtVenueOrderCap(SOME_SWEEP_CLOCK).exchange();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(stopped));

        // when
        handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

        // then
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      void shouldAnswerNoWaitWhenTheCapStopIsRunAgain() {
        // given
        handler = handlerWithCap(new VenueOrderCap(1));
        var stopped = firstOrderPostedExchange().stopAtVenueOrderCap(SOME_SWEEP_CLOCK).exchange();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(stopped));

        // when
        var actual = handler.requestVenueOrder(SOME_EXCHANGE_ID, 2);

        // then
        assertThat(actual).isNull();
      }

      @Test
      void shouldRefuseAnOrderOutOfTurn() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(
          firstOrderSettledExchange(PART_FILLED_ORDER)));

        // when / then
        assertThatThrownBy(() -> handler.requestVenueOrder(SOME_EXCHANGE_ID, 2))
          .isInstanceOf(IllegalStateException.class)
          .hasMessage("Exchange %s cannot request Venue Order 2 in VENUE_ORDER_COMPLETED".formatted(SOME_EXCHANGE_ID));
      }
    }

    @Nested
    class WhenApplyingAnOrderResult {

      @Test
      void shouldSaveTheCompletedOrder() {
        // given
        var ordering = firstOrderingExchange();
        var change = venueOrderSettled(ordering, 1, PART_FILLED_ORDER).getFirst();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordering));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        handler.applyVenueOrder(SOME_EXCHANGE_ID, 1, PART_FILLED_ORDER);

        // then
        then(exchanges).should().save(change.exchange());
      }

      @Test
      void shouldSayWhatFollowsACompletedOrder() {
        // given
        var ordering = firstOrderingExchange();
        var change = venueOrderSettled(ordering, 1, PART_FILLED_ORDER).getFirst();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordering));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        var actual = handler.applyVenueOrder(SOME_EXCHANGE_ID, 1, PART_FILLED_ORDER);

        // then
        assertThat(actual).isEqualTo(ConversionStep.POST_THEN_REPRICE);
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldSaveTheFailedOrderAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
        // given
        var ordering = firstOrderingExchange();
        var change = venueOrderSettled(ordering, 1, FAILED_ORDER).getFirst();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordering));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        handler.applyVenueOrder(SOME_EXCHANGE_ID, 1, FAILED_ORDER);

        // then
        then(exchanges).should().save(change.exchange());
        assertThat(output.getAll()).containsPattern("ERROR .*Venue Order failed, the Exchange waits for an operator "
          + "exchangeId=" + SOME_EXCHANGE_ID + " number=1");
      }

      @Test
      void shouldSayTheExchangeStopsAfterAFailedOrder() {
        // given
        var ordering = firstOrderingExchange();
        var change = venueOrderSettled(ordering, 1, FAILED_ORDER).getFirst();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordering));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        var actual = handler.applyVenueOrder(SOME_EXCHANGE_ID, 1, FAILED_ORDER);

        // then
        assertThat(actual).isEqualTo(ConversionStep.STOP);
      }

      @Test
      void shouldWriteNothingWhenTheSecondResultIsAppliedAgain() {
        // given
        var settled = settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(settled));

        // when
        handler.applyVenueOrder(SOME_EXCHANGE_ID, 2, FILLED_SECOND_ORDER);

        // then
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      void shouldSayTheSameWhenTheSecondResultIsAppliedAgain() {
        // given
        var settled = settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(settled));

        // when
        var actual = handler.applyVenueOrder(SOME_EXCHANGE_ID, 2, FILLED_SECOND_ORDER);

        // then
        assertThat(actual).isEqualTo(ConversionStep.POST_THEN_END);
      }

      @Test
      void shouldRefuseAResultOfAnOrderNotRequested() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(firstOrderingExchange()));

        // when / then
        assertThatThrownBy(() -> handler.applyVenueOrder(SOME_EXCHANGE_ID, 2, FILLED_SECOND_ORDER))
          .isInstanceOf(IllegalStateException.class)
          .hasMessage("Exchange %s has no Venue Order 2".formatted(SOME_EXCHANGE_ID));
      }
    }

    @Nested
    class WhenAnOrderTimesOut {

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldSaveTheFailedStepAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
        // given
        var ordering = firstOrderingExchange();
        var change = ordering.failVenueOrder(SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordering));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        handler.venueOrderTimedOut(SOME_EXCHANGE_ID, 1);

        // then
        then(exchanges).should().save(change.exchange());
        assertThat(output.getAll()).containsPattern("ERROR .*Venue Order timed out, the Exchange waits for an operator "
          + "exchangeId=" + SOME_EXCHANGE_ID + " reference=" + FIRST_ORDER_REFERENCE);
      }

      @Test
      void shouldSaveTheSecondOrdersTimeoutOnceWhenRunAgain() {
        // given
        var ordering = secondOrderingExchange();
        var change = ordering.failVenueOrder(SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordering),
          Optional.of(change.exchange()));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());
        handler.venueOrderTimedOut(SOME_EXCHANGE_ID, 2);

        // when
        handler.venueOrderTimedOut(SOME_EXCHANGE_ID, 2);

        // then
        then(exchanges).should().save(change.exchange());
      }

      @Test
      void shouldWriteNothingOnceTimedOut() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(firstOrderTimedOutExchange()));

        // when
        handler.venueOrderTimedOut(SOME_EXCHANGE_ID, 1);

        // then
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      void shouldWriteNothingForAnEarlierOrder() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(secondOrderingExchange()));

        // when
        handler.venueOrderTimedOut(SOME_EXCHANGE_ID, 1);

        // then
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }
    }

    @Nested
    class WhenRequestingAnOrdersPosting {

      @Test
      void shouldSaveTheExchangeAndPublishThePosting() {
        // given
        var completed = firstOrderSettledExchange(PART_FILLED_ORDER);
        var change = completed.requestVenueOrderPosting(1, SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(completed));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        handler.requestVenueOrderPosting(SOME_EXCHANGE_ID, 1);

        // then
        then(exchanges).should().save(change.exchange());
        then(eventPublisher).should().publish(change.event());
      }

      @Test
      void shouldSayWhatTheWorkflowWaitsForAfterThePostingRequest() {
        // given
        var completed = firstOrderSettledExchange(PART_FILLED_ORDER);
        var change = completed.requestVenueOrderPosting(1, SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(completed));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        var actual = handler.requestVenueOrderPosting(SOME_EXCHANGE_ID, 1);

        // then
        assertThat(actual).isEqualTo(new ResultWait(FIRST_ORDER_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
      }

      @Test
      void shouldWriteNothingForTheSecondOrderRequestedAgain() {
        // given
        var completed = settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting(completed, 2)));

        // when
        handler.requestVenueOrderPosting(SOME_EXCHANGE_ID, 2);

        // then
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      void shouldAnswerTheSameWaitForTheSecondOrderRequestedAgain() {
        // given
        var completed = settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting(completed, 2)));

        // when
        var actual = handler.requestVenueOrderPosting(SOME_EXCHANGE_ID, 2);

        // then
        assertThat(actual).isEqualTo(new ResultWait(SECOND_ORDER_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
      }
    }

    @Nested
    class WhenApplyingAnOrdersPostingResult {

      @Test
      void shouldSaveTheCompletedPostingWhenPosted() {
        // given
        var posting = firstOrderPostingExchange();
        var change = posting.venueOrderPostingSteps(1, PostingOutcome.POSTED, SOME_SWEEP_CLOCK).getFirst()
          .apply(posting);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        handler.applyVenueOrderPosting(SOME_EXCHANGE_ID, 1, FIRST_ORDER_POSTING_REFERENCE, PostingOutcome.POSTED);

        // then
        then(exchanges).should().save(change.exchange());
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldSaveTheFailedPostingAndReportThatAnOperatorIsAwaitedWhenRefused(CapturedOutput output) {
        // given
        var posting = firstOrderPostingExchange();
        var change = posting.refusePosting(FIRST_ORDER_POSTING_REFERENCE).exchange()
          .failVenueOrderPosting(SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        handler.applyVenueOrderPosting(SOME_EXCHANGE_ID, 1, FIRST_ORDER_POSTING_REFERENCE, PostingOutcome.REFUSED);

        // then
        then(exchanges).should().save(change.exchange());
        assertThat(output.getAll()).containsPattern("ERROR .*Venue Order Posting refused, the Exchange waits for an "
          + "operator exchangeId=" + SOME_EXCHANGE_ID + " reference=" + FIRST_ORDER_POSTING_REFERENCE);
      }

      @Test
      void shouldSaveTheSecondOrdersPostingOnceWhenRunAgain() {
        // given
        var posting = posting(settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER), 2);
        var change = posting.venueOrderPostingSteps(2, PostingOutcome.POSTED, SOME_SWEEP_CLOCK).getFirst()
          .apply(posting);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting),
          Optional.of(change.exchange()));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());
        handler.applyVenueOrderPosting(SOME_EXCHANGE_ID, 2, SECOND_ORDER_POSTING_REFERENCE, PostingOutcome.POSTED);

        // when
        handler.applyVenueOrderPosting(SOME_EXCHANGE_ID, 2, SECOND_ORDER_POSTING_REFERENCE, PostingOutcome.POSTED);

        // then
        then(exchanges).should().save(change.exchange());
      }

      @ParameterizedTest
      @EnumSource(PostingOutcome.class)
      void shouldWriteNothingWhenTheResultWasAlreadyApplied(PostingOutcome outcome) {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(firstOrderPostedExchange()));

        // when
        handler.applyVenueOrderPosting(SOME_EXCHANGE_ID, 1, venueOrderPostingReference(SOME_EXCHANGE_ID, 1), outcome);

        // then
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }
    }

    @Nested
    class WhenAnOrdersPostingTimesOut {

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldSaveTheFailedPostingAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
        // given
        var posting = firstOrderPostingExchange();
        var change = posting.failVenueOrderPosting(SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        handler.venueOrderPostingTimedOut(SOME_EXCHANGE_ID, 1);

        // then
        then(exchanges).should().save(change.exchange());
        assertThat(output.getAll()).containsPattern("ERROR .*Venue Order Posting timed out, the Exchange waits for an "
          + "operator exchangeId=" + SOME_EXCHANGE_ID + " reference=" + FIRST_ORDER_POSTING_REFERENCE);
      }

      @Test
      void shouldSaveTheSecondOrdersPostingTimeoutOnceWhenRunAgain() {
        // given
        var posting = posting(settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER), 2);
        var change = posting.failVenueOrderPosting(SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting),
          Optional.of(change.exchange()));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());
        handler.venueOrderPostingTimedOut(SOME_EXCHANGE_ID, 2);

        // when
        handler.venueOrderPostingTimedOut(SOME_EXCHANGE_ID, 2);

        // then
        then(exchanges).should().save(change.exchange());
      }

      @Test
      void shouldWriteNothingOnceRecorded() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(firstOrderPostedExchange()));

        // when
        handler.venueOrderPostingTimedOut(SOME_EXCHANGE_ID, 1);

        // then
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }
    }

    private ExchangeCommandHandler handlerWithCap(VenueOrderCap cap) {
      return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
        new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), cap, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
        new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN,
        new ExchangeStateUpdater(), SOME_SWEEP_CLOCK);
    }
  }

  @Nested
  class PayoutTests {

    @BeforeEach
    void setUp() {
      handler = payoutHandler(SOME_MARGIN);
    }

    @Nested
    class WhenRequestingThePayout {

      @Test
      void shouldSaveThePayoutAndPublishSendingAndTheWithdrawal() {
        // given
        var converted = convertedExchange();
        var changes = payoutEntered(converted);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(converted));
        given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

        // when
        handler.requestPayout(SOME_EXCHANGE_ID);

        // then
        then(exchanges).should().save(changes.getLast().exchange());
        then(eventPublisher).should().publish(changes.getFirst().event());
        then(eventPublisher).should().publish(changes.getLast().event());
      }

      @Test
      void shouldSayWhatTheWorkflowWaitsFor() {
        // given
        var converted = convertedExchange();
        var changes = payoutEntered(converted);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(converted));
        given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

        // when
        var actual = handler.requestPayout(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEqualTo(new ResultWait(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_TIMEOUT));
      }

      @Test
      void shouldWriteNothingAndAnswerTheSameWaitWhenRequestedAgain() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(payoutTimedOutExchange()));

        // when
        var actual = handler.requestPayout(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEqualTo(new ResultWait(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_TIMEOUT));
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldStopForAnOperatorWhenThereIsNothingToPayOut(CapturedOutput output) {
        // given
        handler = payoutHandler(new Margin(new BigDecimal("0.9999999999")));
        var converted = convertedExchange();
        var change = converted.stopPayout(SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(converted));

        // when
        var actual = handler.requestPayout(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isNull();
        then(exchanges).should().save(change.exchange());
        then(eventPublisher).should().publish(change.event());
        assertThat(output.getAll()).containsPattern("ERROR .*Nothing to pay out, the Exchange waits for an operator "
          + "exchangeId=" + SOME_EXCHANGE_ID);
      }

      @Test
      void shouldWriteNothingOnceStoppedForAnOperator() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(convertedExchange()
          .stopPayout(SOME_SWEEP_CLOCK).exchange()));

        // when
        var actual = handler.requestPayout(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isNull();
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      void shouldRefuseBeforeTheConversionHasEnded() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(firstOrderPostingExchange()));

        // when / then
        assertThatThrownBy(() -> handler.requestPayout(SOME_EXCHANGE_ID))
          .isInstanceOf(IllegalStateException.class);
        then(eventPublisher).shouldHaveNoInteractions();
      }
    }

    @Nested
    class WhenApplyingThePayoutResult {

      @Test
      void shouldSaveTheCompletedPayoutAndPublishFinished() {
        // given
        var payingOut = payingOutExchange();
        var change = paidOut(payingOut, COMPLETED_PAYOUT).getFirst();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(payingOut));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        var actual = handler.applyPayout(SOME_EXCHANGE_ID, COMPLETED_PAYOUT);

        // then
        assertThat(actual).isEqualTo(PayoutOutcome.COMPLETED);
        then(exchanges).should().save(change.exchange());
        then(eventPublisher).should().publish(change.event());
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldSaveTheFailedPayoutAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
        // given
        var payingOut = payingOutExchange();
        var change = paidOut(payingOut, FAILED_PAYOUT).getFirst();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(payingOut));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        var actual = handler.applyPayout(SOME_EXCHANGE_ID, FAILED_PAYOUT);

        // then
        assertThat(actual).isEqualTo(PayoutOutcome.FAILED);
        then(exchanges).should().save(change.exchange());
        assertThat(output.getAll()).containsPattern("ERROR .*Payout failed, the Exchange waits for an operator "
          + "exchangeId=" + SOME_EXCHANGE_ID + " reference=" + SOME_PAYOUT_REFERENCE);
      }

      @Test
      void shouldWriteNothingAndAnswerTheSameForAResultAppliedAgain() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(paidOutExchange()));

        // when
        var actual = handler.applyPayout(SOME_EXCHANGE_ID, COMPLETED_PAYOUT);

        // then
        assertThat(actual).isEqualTo(PayoutOutcome.COMPLETED);
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      void shouldRefuseAResultWhenNoPayoutWasRequested() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(convertedExchange()));

        // when / then
        assertThatThrownBy(() -> handler.applyPayout(SOME_EXCHANGE_ID, COMPLETED_PAYOUT))
          .isInstanceOf(IllegalStateException.class)
          .hasMessage("Exchange %s has no reported payout".formatted(SOME_EXCHANGE_ID));
      }
    }

    @Nested
    class WhenThePayoutTimesOut {

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldFailTheStepAndReportThatAnOperatorIsAwaited(CapturedOutput output) {
        // given
        var payingOut = payingOutExchange();
        var change = payingOut.failPayout(SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(payingOut));

        // when
        handler.payoutTimedOut(SOME_EXCHANGE_ID);

        // then
        then(exchanges).should().save(change.exchange());
        assertThat(output.getAll()).containsPattern("ERROR .*Payout timed out, the Exchange waits for an operator "
          + "exchangeId=" + SOME_EXCHANGE_ID + " reference=" + SOME_PAYOUT_REFERENCE);
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldReportTheRetriedPayoutsReferenceWhenItTimesOut(CapturedOutput output) {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(retried(payoutRefusedExchange())));

        // when
        handler.payoutTimedOut(SOME_EXCHANGE_ID);

        // then
        assertThat(output.getAll()).containsPattern("ERROR .*Payout timed out, the Exchange waits for an operator "
          + "exchangeId=" + SOME_EXCHANGE_ID + " reference=" + SOME_PAYOUT_REFERENCE + ":2");
      }

      @Test
      void shouldWriteNothingOnceTheResultIsApplied() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(paidOutExchange()));

        // when
        handler.payoutTimedOut(SOME_EXCHANGE_ID);

        // then
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }
    }

    @Nested
    class WhenPostingThePayout {

      @Test
      void shouldSaveTheExchangeAndPublishThePosting() {
        // given
        var paid = paidOutExchange();
        var change = paid.requestPayoutPosting(SOME_SWEEP_CLOCK);
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(paid));
        given(exchanges.save(change.exchange())).willReturn(change.exchange());

        // when
        var actual = handler.requestPayoutPosting(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEqualTo(new ResultWait(SOME_PAYOUT_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
        then(exchanges).should().save(change.exchange());
        then(eventPublisher).should().publish(change.event());
      }

      @Test
      void shouldWriteNothingAndAnswerTheSameWaitWhenRequestedAgain() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(payoutPostingExchange()));

        // when
        var actual = handler.requestPayoutPosting(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEqualTo(new ResultWait(SOME_PAYOUT_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      void shouldSaveARecordedPosting() {
        // given
        var posting = payoutPostingExchange();
        var change = new ExchangeStateUpdater().apply(posting, posting.payoutPostingSteps(PostingOutcome.POSTED,
          SOME_SWEEP_CLOCK)).getLast();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));

        // when
        handler.applyPayoutPosting(SOME_EXCHANGE_ID, PostingOutcome.POSTED);

        // then
        then(exchanges).should().save(change.exchange());
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldSaveARefusedPostingAndReportItForAnOperator(CapturedOutput output) {
        // given
        var posting = payoutPostingExchange();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));

        // when
        handler.applyPayoutPosting(SOME_EXCHANGE_ID, PostingOutcome.REFUSED);

        // then
        then(exchanges).should().save(posting.failPayoutPosting(SOME_SWEEP_CLOCK).exchange());
        assertThat(output.getAll()).containsPattern("ERROR .*Payout Posting refused, an operator must record it "
          + "exchangeId=" + SOME_EXCHANGE_ID + " reference=" + SOME_PAYOUT_POSTING_REFERENCE);
      }

      @Test
      void shouldWriteNothingForAPostingResultAppliedAgain() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(payoutPostedExchange()));

        // when
        handler.applyPayoutPosting(SOME_EXCHANGE_ID, PostingOutcome.POSTED);

        // then
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldFailThePostingWhenNoResultCameInTime(CapturedOutput output) {
        // given
        var posting = payoutPostingExchange();
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));

        // when
        handler.payoutPostingTimedOut(SOME_EXCHANGE_ID);

        // then
        then(exchanges).should().save(posting.failPayoutPosting(SOME_SWEEP_CLOCK).exchange());
        assertThat(output.getAll()).containsPattern("ERROR .*Payout Posting timed out, an operator must record it "
          + "exchangeId=" + SOME_EXCHANGE_ID);
      }

      @Test
      void shouldWriteNothingForAPostingTimeoutOnceRecorded() {
        // given
        given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(payoutPostedExchange()));

        // when
        handler.payoutPostingTimedOut(SOME_EXCHANGE_ID);

        // then
        then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }
    }

    private ExchangeCommandHandler payoutHandler(Margin margin) {
      return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
        new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
        new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        margin, new ExchangeStateUpdater(), SOME_SWEEP_CLOCK);
    }
  }

  @Nested
  class RefundTests {

    private static final String CAUSE = "custody-service refused the call with 400";
    private static final ResultWait REFUND_WAIT = new ResultWait(SOME_REFUND_REFERENCE, SOME_REFUND_TIMEOUT);

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
        new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
        new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN,
        new ExchangeStateUpdater(),
        SOME_REFUND_CLOCK);
    }

    @Test
    void shouldSaveOnceThenPublishTheStatusChangeAndTheRefundRequestInOrder() {
      // given
      var screened = screenedExchange();
      var changes = refundEntered(screened);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      var actual = handler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).contains(REFUND_WAIT);
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(changes.getLast().exchange());
      then(eventPublisher).should(inOrder).publish(changes.getFirst().event());
      then(eventPublisher).should(inOrder).publish(changes.getLast().event());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopWithNothingToRefundWhenTheDepositIsNoLargerThanTheFee(CapturedOutput output) {
      // given
      var screened = screenedExchange();
      var change = screened.stopRefundUnavailable(SOME_REFUND_REASON, SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, cryptoAmount("0.5", Asset.BTC));

      // then
      assertThat(actual).isEmpty();
      then(eventPublisher).should().publish(change.event());
      then(eventPublisher).shouldHaveNoMoreInteractions();
      assertThat(output.getAll()).containsPattern("INFO .*Nothing can be refunded");
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"REFUND_TRIGGERED", "REFUND_COMPLETED", "REFUND_FAILED"})
    void shouldWriteNothingAndGiveTheWaitOnceTheRefundWasRequested(Exchange.Stage stage) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundRequestedExchange(stage)));

      // when
      var actual = handler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).contains(REFUND_WAIT);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldMoveToRefundPendingWithoutARefundAddress(CapturedOutput output) {
      // given
      var screened = screenedExchangeWithoutRefundAddress();
      var change = screened.stopWithoutRefundAddress(SOME_REFUND_REASON, SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.stopWithoutRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

      // then
      assertThat(actual).isEmpty();
      then(eventPublisher).should().publish(change.event());
      assertThat(output.getAll())
        .containsPattern("INFO .*No Refund Address on file, the Exchange waits for the Guest's Refund Address "
          + "exchangeId=" + SOME_EXCHANGE_ID)
        .doesNotContain("ERROR");
    }

    @Test
    void shouldWriteNothingAndGiveNoWaitWhileARefundAddressIsWanted() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));

      // when
      var actual = handler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).isEmpty();
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRequestTheRefundToTheAddressGivenInRefundPending() {
      // given
      var given = refundAddressGivenExchange();
      var changes = refundEntered(given);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(given));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      var actual = handler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).contains(REFUND_WAIT);
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(changes.getLast().exchange());
      then(eventPublisher).should(inOrder).publish(changes.getFirst().event());
      then(eventPublisher).should(inOrder).publish(changes.getLast().event());
    }

    @Test
    void shouldStopWithNothingToRefundOnceTheAddressIsGiven() {
      // given
      var given = refundAddressGivenExchange();
      var change = given.stopRefundUnavailable(SOME_REFUND_REASON, SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(given));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, cryptoAmount("0.5", Asset.BTC));

      // then
      assertThat(actual).isEmpty();
      then(eventPublisher).should().publish(change.event());
      then(eventPublisher).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldSaveTheRefundAddressGivenAndPublishThatItWasGiven() {
      // given
      var pending = refundAddressMissingExchange();
      var change = pending.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldHoldAnAddressGivenAfterTheMoveForAnOperator(CapturedOutput output) {
      // given
      var posted = holdingPostedExchange();
      var held = posted.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
      given(exchanges.save(held)).willReturn(held);

      // when
      handler.giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(output.getAll()).containsPattern("ERROR .*Refund Address held after the move to the holding wallet, "
        + "the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID + " stage=HOLDING_POSTING_COMPLETED");
    }

    @Test
    void shouldPublishNothingForAnAddressHeldAfterTheMove() {
      // given
      var posted = holdingPostedExchange();
      var held = posted.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
      given(exchanges.save(held)).willReturn(held);

      // when
      handler.giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      then(eventPublisher).should().publish(null);
      then(eventPublisher).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldAnswerTheExchangeWithTheRefundAddressGiven() {
      // given
      var pending = refundAddressMissingExchange();
      var change = pending.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).isEqualTo(change.exchange());
    }

    @Test
    void shouldAnswerARetryWithTheSameKeyAndAddressWithTheExchangeAsItIs() {
      // given
      var given = refundAddressGivenExchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(given));

      // when
      var actual = handler.giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      assertThat(actual).isEqualTo(given);
    }

    @Test
    void shouldWriteNothingForARetryWithTheSameKeyAndAddress() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressGivenExchange()));

      // when
      handler.giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenARefundAddressIsGivenAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressGivenExchange()));

      // when / then
      assertThatThrownBy(() -> handler.giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS,
        OTHER_REFUND_ADDRESS_KEY))
        .isInstanceOf(RefundAddressNotWantedException.class)
        .hasMessage("Exchange %s wants no Refund Address".formatted(SOME_EXCHANGE_ID));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopInTheRefundsFailedStageWhenTheRefundCannotBeRequestedOnceTheAddressIsGiven() {
      // given
      var given = refundAddressGivenExchange();
      var change = given.failRefundRequest(SOME_REFUND_REASON, SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(given));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, CAUSE);

      // then
      assertThat(actual).isEmpty();
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldTryTheRefundAgainWhenARefundAddressArrivedSinceItWasRead() {
      // given
      var screened = screenedExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));

      // when / then
      assertThatThrownBy(() -> handler.stopWithoutRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_REASON))
        .isInstanceOf(ConcurrentChangeException.class)
        .hasMessage("The Exchange %s got a Refund Address at the same moment; send the change again"
          .formatted(SOME_EXCHANGE_ID));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenStoppedWithoutARefundAddressAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));

      // when
      var actual = handler.stopWithoutRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

      // then
      assertThat(actual).isEmpty();
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopInTheRefundsFailedStageWhenTheRefundCannotBeRequested(CapturedOutput output) {
      // given
      var screened = screenedExchange();
      var change = screened.failRefundRequest(SOME_REFUND_REASON, SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, CAUSE);

      // then
      assertThat(actual).isEmpty();
      then(eventPublisher).should().publish(change.event());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Refund could not be requested, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID
          + " cause=" + CAUSE);
    }

    @Test
    void shouldGiveTheRefundsWaitWhenAnEarlierAttemptRequestedIt() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundingExchange()));

      // when
      var actual = handler.refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, CAUSE);

      // then
      assertThat(actual).contains(REFUND_WAIT);
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"REFUND_UNAVAILABLE", "REFUND_ADDRESS_MISSING",
      "REFUND_FAILED"})
    void shouldWriteNothingAndGiveNoWaitOnceStoppedWithNoTransfer(Exchange.Stage stage) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(stoppedExchange(stage)));

      // when
      var actual = handler.refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, CAUSE);

      // then
      assertThat(actual).isEmpty();
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldApplyAConfirmedRefundOnce() {
      // given
      var refunding = refundingExchange();
      var changes = refunded(refunding, COMPLETED_REFUND);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refunding),
        Optional.of(changes.getLast().exchange()));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      handler.applyRefund(SOME_EXCHANGE_ID, COMPLETED_REFUND);
      handler.applyRefund(SOME_EXCHANGE_ID, COMPLETED_REFUND);

      // then
      then(exchanges).should(times(1)).save(changes.getLast().exchange());
      then(eventPublisher).should(times(1)).publish(changes.getLast().event());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldReportAFailedRefundForAnOperator(CapturedOutput output) {
      // given
      var refunding = refundingExchange();
      var changes = refunded(refunding, FAILED_REFUND);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refunding));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      handler.applyRefund(SOME_EXCHANGE_ID, FAILED_REFUND);

      // then
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Refund failed, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopForAnOperatorWhenNoRefundResultCameInTimeOnce(CapturedOutput output) {
      // given
      var refunding = refundingExchange();
      var change = refunding.failRefund(SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refunding),
        Optional.of(change.exchange()));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.refundTimedOut(SOME_EXCHANGE_ID);
      handler.refundTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should(times(1)).save(change.exchange());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Refund timed out, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldRequestTheRefundPostingOnce() {
      // given
      var refundedOne = refundedExchange();
      var change = refundedOne.requestRefundPosting(SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundedOne),
        Optional.of(change.exchange()));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handler.requestRefundPosting(SOME_EXCHANGE_ID);
      var actual = handler.requestRefundPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(SOME_REFUND_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
      then(eventPublisher).should(times(1)).publish(change.event());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldReportARefusedRefundPostingForAnOperator(CapturedOutput output) {
      // given
      var posting = refundPostingExchange();
      var failed = new ExchangeStateUpdater().apply(posting, posting.refundPostingSteps(PostingOutcome.REFUSED,
        SOME_REFUND_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(failed)).willReturn(failed);

      // when
      handler.applyRefundPosting(SOME_EXCHANGE_ID, refundPostingReference(SOME_EXCHANGE_ID), PostingOutcome.REFUSED);

      // then
      then(exchanges).should().save(failed);
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Refund Posting refused, an operator must record it exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldCompleteTheRefundPostingWhenRecorded() {
      // given
      var posting = refundPostingExchange();
      var posted = new ExchangeStateUpdater().apply(posting, posting.refundPostingSteps(PostingOutcome.POSTED,
        SOME_REFUND_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(posted)).willReturn(posted);

      // when
      handler.applyRefundPosting(SOME_EXCHANGE_ID, refundPostingReference(SOME_EXCHANGE_ID), PostingOutcome.POSTED);

      // then
      then(exchanges).should().save(posted);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldFailTheRefundPostingWhenNoResultCameInTime(CapturedOutput output) {
      // given
      var posting = refundPostingExchange();
      var failed = posting.failRefundPosting(SOME_REFUND_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));
      given(exchanges.save(failed)).willReturn(failed);

      // when
      handler.refundPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(failed);
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Refund Posting timed out, an operator must record it exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldWriteNothingForARefundPostingResultAppliedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundPostedExchange()));

      // when
      handler.applyRefundPosting(SOME_EXCHANGE_ID, refundPostingReference(SOME_EXCHANGE_ID), PostingOutcome.POSTED);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingForARefusedRefundPostingAppliedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundPostingRefusedExchange()));

      // when
      handler.applyRefundPosting(SOME_EXCHANGE_ID, refundPostingReference(SOME_EXCHANGE_ID), PostingOutcome.REFUSED);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingForARefundPostingTimeoutOnceRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundPostedExchange()));

      // when
      handler.refundPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingForARefundPostingTimeoutRecordedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundPostingFailedExchange()));

      // when
      handler.refundPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    private Exchange refundRequestedExchange(Exchange.Stage stage) {
      return switch (stage) {
        case REFUND_TRIGGERED -> refundingExchange();
        case REFUND_COMPLETED -> refundedExchange();
        default -> refundTimedOutExchange();
      };
    }

    private Exchange stoppedExchange(Exchange.Stage stage) {
      return switch (stage) {
        case REFUND_UNAVAILABLE -> refundUnavailableExchange();
        case REFUND_ADDRESS_MISSING -> refundAddressMissingExchange();
        default -> refundUnrequestedExchange();
      };
    }
  }

  @Nested
  class ApprovalTests {

    private static final String SWEEP_CAUSE = "venue-service refused the funding address query with 400";
    private static final String REFUND_CAUSE = "custody-service refused the call with 400";

    @Test
    void shouldSaveOnceThenPublishTheStatusChangeToAwaitingApproval() {
      // given
      var screened = screenedExchange();
      var change = screened.awaitApproval(DRIFTED_RECEIVE, SOME_APPROVAL_TIMEOUT, SOME_APPROVAL_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handlerAt(SOME_APPROVAL_CLOCK).awaitApproval(SOME_EXCHANGE_ID, DRIFTED_RECEIVE);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
    }

    @Test
    void shouldAnswerTheDeadlineForTheGuestsAnswer() {
      // given
      var screened = screenedExchange();
      var change = screened.awaitApproval(DRIFTED_RECEIVE, SOME_APPROVAL_TIMEOUT, SOME_APPROVAL_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handlerAt(SOME_APPROVAL_CLOCK).awaitApproval(SOME_EXCHANGE_ID, DRIFTED_RECEIVE);

      // then
      assertThat(actual).isEqualTo(SOME_APPROVAL_DEADLINE);
    }

    @Test
    void shouldAnswerTheDeadlineOnFileOnceAwaitingApprovalWasEntered() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(approvedExchange()));

      // when
      var actual = handlerAt(SOME_ANSWER_CLOCK).awaitApproval(SOME_EXCHANGE_ID, DRIFTED_RECEIVE);

      // then
      assertThat(actual).isEqualTo(SOME_APPROVAL_DEADLINE);
    }

    @Test
    void shouldWriteNothingWhenAwaitingApprovalIsEnteredAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaitingApprovalExchange()));

      // when
      handlerAt(SOME_ANSWER_CLOCK).awaitApproval(SOME_EXCHANGE_ID, DRIFTED_RECEIVE);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @EnumSource(value = ApprovalAnswer.class, names = {"APPROVED", "DECLINED"})
    void shouldSaveTheAnswerThenPublishThatItWasGiven(ApprovalAnswer answer) {
      // given
      var awaiting = awaitingApprovalExchange();
      var change = awaiting.answerApproval(answer, SOME_APPROVAL_KEY, SOME_ANSWER_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaiting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handlerAt(SOME_ANSWER_CLOCK).answerApproval(SOME_EXCHANGE_ID, answer, SOME_APPROVAL_KEY);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
    }

    @Test
    void shouldAnswerTheExchangeWithTheAnswerSaved() {
      // given
      var awaiting = awaitingApprovalExchange();
      var change = awaiting.answerApproval(ApprovalAnswer.APPROVED, SOME_APPROVAL_KEY, SOME_ANSWER_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaiting));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handlerAt(SOME_ANSWER_CLOCK).answerApproval(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED,
        SOME_APPROVAL_KEY);

      // then
      assertThat(actual).isEqualTo(change.exchange());
    }

    @Test
    void shouldAnswerARetryWithTheSameKeyAndAnswerWithTheExchangeAsItIs() {
      // given
      var approved = approvedExchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(approved));

      // when
      var actual = handlerAt(SOME_ANSWER_CLOCK).answerApproval(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED,
        SOME_APPROVAL_KEY);

      // then
      assertThat(actual).isEqualTo(approved);
    }

    @Test
    void shouldWriteNothingForARetryWithTheSameKeyAndAnswer() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(approvedExchange()));

      // when
      handlerAt(SOME_ANSWER_CLOCK).answerApproval(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, SOME_APPROVAL_KEY);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheSameKeyComesWithTheOtherAnswer() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(approvedExchange()));
      var handler = handlerAt(SOME_ANSWER_CLOCK);

      // when / then
      assertThatThrownBy(() -> handler.answerApproval(SOME_EXCHANGE_ID, ApprovalAnswer.DECLINED, SOME_APPROVAL_KEY))
        .isInstanceOf(IdempotencyException.class)
        .hasMessage("The Idempotency-Key %s was already used for a different request".formatted(SOME_APPROVAL_KEY));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenAnAnswerIsGivenAgainWithAnotherKey() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(approvedExchange()));
      var handler = handlerAt(SOME_ANSWER_CLOCK);

      // when / then
      assertThatThrownBy(() -> handler.answerApproval(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, OTHER_APPROVAL_KEY))
        .isInstanceOf(ApprovalNotWantedException.class)
        .hasMessage("Exchange %s waits for no answer to a new Estimate".formatted(SOME_EXCHANGE_ID));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenAnAnswerComesAtTheDeadline() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaitingApprovalExchange()));
      var handler = handlerAt(SOME_DEADLINE_CLOCK);

      // when / then
      assertThatThrownBy(() -> handler.answerApproval(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, SOME_APPROVAL_KEY))
        .isInstanceOf(ApprovalNotWantedException.class);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRecordThatTheTimeRanOutWithNoAnswer() {
      // given
      var awaiting = awaitingApprovalExchange();
      var timedOut = awaiting.closeApproval(SOME_DEADLINE_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaiting));

      // when
      handlerAt(SOME_DEADLINE_CLOCK).closeApproval(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(timedOut);
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @MethodSource("closedApprovals")
    void shouldCloseWithTheAnswerOnFileOrTheTimeout(Exchange exchange, ApprovalAnswer expected) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));

      // when
      var actual = handlerAt(SOME_DEADLINE_CLOCK).closeApproval(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @ParameterizedTest
    @MethodSource("answeredApprovals")
    void shouldWriteNothingWhenClosedWithAnAnswerOnFile(Exchange answered) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(answered));

      // when
      handlerAt(SOME_DEADLINE_CLOCK).closeApproval(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopAnApprovedExchangeInTheSweepsFailedStageWhenTheSweepCannotBeRequested(CapturedOutput output) {
      // given
      var approved = approvedExchange();
      var change = approved.failSweepRequest(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(approved));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handlerAt(SOME_SWEEP_CLOCK).sweepUnrequested(SOME_EXCHANGE_ID, SWEEP_CAUSE);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Sweep could not be requested, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID
          + " cause=" + SWEEP_CAUSE);
    }

    @ParameterizedTest
    @MethodSource("refusedApprovals")
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopARefusedExchangeInTheRefundsFailedStageWhenTheRefundCannotBeRequested(Exchange refused,
      RefundReason reason, CapturedOutput output) {
      // given
      var change = refused.failRefundRequest(reason, SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refused));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handlerAt(SOME_REFUND_CLOCK).refundUnrequested(SOME_EXCHANGE_ID, reason, REFUND_CAUSE);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Refund could not be requested, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID
          + " cause=" + REFUND_CAUSE);
    }

    @Test
    void shouldWriteNothingWhenTheSweepCannotBeRequestedForAnExchangeStillAwaitingAnAnswer() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaitingApprovalExchange()));

      // when
      handlerAt(SOME_SWEEP_CLOCK).sweepUnrequested(SOME_EXCHANGE_ID, SWEEP_CAUSE);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @MethodSource("refundUnrequestedLeavesAlone")
    void shouldWriteNothingWhenTheRefundCannotBeRequestedForAnExchangeNotRefused(Exchange notRefused) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(notRefused));

      // when
      handlerAt(SOME_REFUND_CLOCK).refundUnrequested(SOME_EXCHANGE_ID, RefundReason.APPROVAL_TIMED_OUT,
        REFUND_CAUSE);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    static Stream<Exchange> refundUnrequestedLeavesAlone() {
      return Stream.of(awaitingApprovalExchange(), approvedExchange());
    }

    static Stream<Arguments> refusedApprovals() {
      return Stream.of(Arguments.of(declinedExchange(), RefundReason.ESTIMATE_DECLINED),
        Arguments.of(timedOutApprovalExchange(), RefundReason.APPROVAL_TIMED_OUT));
    }

    static Stream<Arguments> closedApprovals() {
      return Stream.of(Arguments.of(awaitingApprovalExchange(), ApprovalAnswer.TIMED_OUT),
        Arguments.of(approvedExchange(), ApprovalAnswer.APPROVED),
        Arguments.of(declinedExchange(), ApprovalAnswer.DECLINED),
        Arguments.of(timedOutApprovalExchange(), ApprovalAnswer.TIMED_OUT));
    }

    static Stream<Exchange> answeredApprovals() {
      return Stream.of(approvedExchange(), declinedExchange(), timedOutApprovalExchange());
    }

    private ExchangeCommandHandler handlerAt(Clock clock) {
      return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
        new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
        new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN,
        new ExchangeStateUpdater(), clock);
    }
  }

  @Nested
  class ReviewTests {

    private static final String SWEEP_CAUSE = "venue-service refused the funding address query with 400";
    private static final String REFUND_CAUSE = "custody-service refused the call with 400";
    private static final CryptoAmount FEE_ABOVE_THE_DEPOSIT = new CryptoAmount(new BigDecimal("0.6"), Asset.BTC);

    @Test
    void shouldRequestTheSweepOfAReleasedExchange() {
      // given
      var released = reviewReleasedExchange();
      var changes = new ExchangeStateUpdater().apply(released,
        released.sweepSteps(SOME_FUNDING_ADDRESS, SOME_SWEEP_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(released));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      handlerAt(SOME_SWEEP_CLOCK).requestSweep(SOME_EXCHANGE_ID, SOME_FUNDING_ADDRESS);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(changes.getLast().exchange());
      changes.forEach(change -> then(eventPublisher).should(inOrder).publish(change.event()));
    }

    @Test
    void shouldWriteNothingWhenTheSweepOfAReleasedExchangeIsRequestedAgain() {
      // given
      var released = reviewReleasedExchange();
      var sweeping = new ExchangeStateUpdater().apply(released,
        released.sweepSteps(SOME_FUNDING_ADDRESS, SOME_SWEEP_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweeping));

      // when
      handlerAt(SOME_SWEEP_CLOCK).requestSweep(SOME_EXCHANGE_ID, SOME_FUNDING_ADDRESS);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldMoveAReleasedExchangeWhoseEstimateDriftedToAwaitingApproval() {
      // given
      var released = reviewReleasedExchange();
      var change = released.awaitApproval(DRIFTED_RECEIVE, SOME_APPROVAL_TIMEOUT, SOME_APPROVAL_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(released));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handlerAt(SOME_APPROVAL_CLOCK).awaitApproval(SOME_EXCHANGE_ID, DRIFTED_RECEIVE);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
    }

    @ParameterizedTest
    @MethodSource("reviewedForRefund")
    void shouldRequestTheRefundOfAReviewedExchange(Exchange reviewed, RefundReason reason) {
      // given
      var changes = new ExchangeStateUpdater().apply(reviewed,
        reviewed.refundSteps(reason, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(reviewed));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      handlerAt(SOME_REFUND_CLOCK).requestRefund(SOME_EXCHANGE_ID, reason, SOME_REFUND_FEE_ESTIMATE);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(changes.getLast().exchange());
      changes.forEach(change -> then(eventPublisher).should(inOrder).publish(change.event()));
    }

    @Test
    void shouldWriteNothingWhenTheRefundOfARefusedExchangeIsRequestedAgain() {
      // given
      var refused = reviewRefusedExchange();
      var refunding = new ExchangeStateUpdater().apply(refused,
        refused.refundSteps(RefundReason.REVIEW_REFUSED, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_CLOCK)).getLast()
        .exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refunding));

      // when
      handlerAt(SOME_REFUND_CLOCK).requestRefund(SOME_EXCHANGE_ID, RefundReason.REVIEW_REFUSED,
        SOME_REFUND_FEE_ESTIMATE);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopARefusedExchangeWhoseDepositIsNoLargerThanTheFee() {
      // given
      var refused = reviewRefusedExchange();
      var change = refused.stopRefundUnavailable(RefundReason.REVIEW_REFUSED, SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refused));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handlerAt(SOME_REFUND_CLOCK).requestRefund(SOME_EXCHANGE_ID, RefundReason.REVIEW_REFUSED,
        FEE_ABOVE_THE_DEPOSIT);

      // then
      assertThat(actual).isEmpty();
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
    }

    @Test
    void shouldStopARefusedExchangeWithoutARefundAddressToWaitForOne() {
      // given
      var refused = reviewRefusedExchangeWithoutRefundAddress();
      var change = refused.stopWithoutRefundAddress(RefundReason.REVIEW_REFUSED, SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refused));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handlerAt(SOME_REFUND_CLOCK).stopWithoutRefundAddress(SOME_EXCHANGE_ID,
        RefundReason.REVIEW_REFUSED);

      // then
      assertThat(actual).isEmpty();
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopAReleasedExchangeInTheSweepsFailedStageWhenTheSweepCannotBeRequested(CapturedOutput output) {
      // given
      var released = reviewReleasedExchange();
      var change = released.failSweepRequest(SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(released));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handlerAt(SOME_SWEEP_CLOCK).sweepUnrequested(SOME_EXCHANGE_ID, SWEEP_CAUSE);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Sweep could not be requested, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID
          + " cause=" + SWEEP_CAUSE);
    }

    @ParameterizedTest
    @MethodSource("reviewedForRefund")
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopAReviewedExchangeInTheRefundsFailedStageWhenTheRefundCannotBeRequested(Exchange reviewed,
      RefundReason reason, CapturedOutput output) {
      // given
      var change = reviewed.failRefundRequest(reason, SOME_REFUND_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(reviewed));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handlerAt(SOME_REFUND_CLOCK).refundUnrequested(SOME_EXCHANGE_ID, reason, REFUND_CAUSE);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Refund could not be requested, the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID
          + " cause=" + REFUND_CAUSE);
    }

    @ParameterizedTest
    @MethodSource("notReleased")
    void shouldWriteNothingWhenTheSweepCannotBeRequestedForAnExchangeNotReleased(Exchange notReleased) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(notReleased));

      // when
      handlerAt(SOME_SWEEP_CLOCK).sweepUnrequested(SOME_EXCHANGE_ID, SWEEP_CAUSE);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheRefundCannotBeRequestedForAnExchangeStillHeld() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));

      // when
      handlerAt(SOME_REFUND_CLOCK).refundUnrequested(SOME_EXCHANGE_ID, RefundReason.REVIEW_REFUSED, REFUND_CAUSE);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @MethodSource("decided")
    void shouldGiveTheOutcomeOnRecord(Exchange reviewed, ReviewOutcome expected) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(reviewed));

      // when
      var actual = handlerAt(SOME_REFUND_CLOCK).reviewOutcome(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(expected);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseToGiveAnOutcomeBeforeTheReviewIsDecided() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));

      // when / then
      assertThatThrownBy(() -> handlerAt(SOME_REFUND_CLOCK).reviewOutcome(SOME_EXCHANGE_ID))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Exchange %s has no review decision".formatted(SOME_EXCHANGE_ID));
    }

    static Stream<Arguments> reviewedForRefund() {
      return Stream.of(Arguments.of(reviewReleasedExchange(), RefundReason.AMOUNT_OUTSIDE_LIMITS),
        Arguments.of(reviewRefusedExchange(), RefundReason.REVIEW_REFUSED));
    }

    static Stream<Exchange> notReleased() {
      return Stream.of(heldExchange(), reviewRefusedExchange());
    }

    static Stream<Arguments> decided() {
      return Stream.of(Arguments.of(reviewReleasedExchange(), ReviewOutcome.RELEASE),
        Arguments.of(reviewRefusedExchange(), ReviewOutcome.REFUND));
    }

    private ExchangeCommandHandler handlerAt(Clock clock) {
      return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
        new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
        new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN,
        new ExchangeStateUpdater(), clock);
    }
  }

  @Nested
  class CooldownTests {

    private static final Clock A_DAY_LATER = Clock.offset(SOME_COOLDOWN_START_CLOCK, Duration.ofDays(1));

    @Test
    void shouldSaveTheStartedCooldownAndPublishNothing() {
      // given
      var finished = payoutPostedExchange();
      var change = finished.startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW, SOME_COOLDOWN_START_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(finished));

      // when
      handlerAt(SOME_COOLDOWN_START_CLOCK).startCooldown(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerWhenTheCooldownEnds() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundPostedExchange()));

      // when
      var actual = handlerAt(SOME_COOLDOWN_START_CLOCK).startCooldown(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SOME_COOLDOWN_END);
    }

    @Test
    void shouldWriteNothingForACooldownStartedAgainADayLater() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(finishedCoolingExchange()));

      // when
      handlerAt(A_DAY_LATER).startCooldown(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerTheRecordedEndForACooldownStartedAgainADayLater() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(finishedCoolingExchange()));

      // when
      var actual = handlerAt(A_DAY_LATER).startCooldown(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(SOME_COOLDOWN_END);
    }

    @Test
    void shouldFailAndWriteNothingForACooldownStartedWhileSweeping() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepingExchange()));
      var cooldownHandler = handlerAt(SOME_COOLDOWN_START_CLOCK);

      // when / then
      assertThatThrownBy(() -> cooldownHandler.startCooldown(SOME_EXCHANGE_ID))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID + " cannot start the Deposit Address cooldown in SWEEP_TRIGGERED");
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldSaveTheReleaseAndPublishItsRequest() {
      // given
      var cooling = finishedCoolingExchange();
      var change = cooling.releaseAddress(SOME_COOLDOWN_END_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(cooling));
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).releaseAddress(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldWriteNothingForAReleaseRequestedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(releasedExchange()));

      // when
      handlerAt(A_DAY_LATER).releaseAddress(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldFailAndWriteNothingForAReleaseBeforeTheCooldownEnds() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(finishedCoolingExchange()));
      var cooldownHandler = handlerAt(SOME_COOLDOWN_START_CLOCK);

      // when / then
      assertThatThrownBy(() -> cooldownHandler.releaseAddress(SOME_EXCHANGE_ID))
        .isInstanceOf(ExchangeStateMachineException.class)
        .hasMessage("Exchange " + SOME_EXCHANGE_ID + " cannot release its Deposit Address in PAYOUT_POSTING_COMPLETED");
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldSaveTheTransferKeepingTheAddressAndPublishNothing() {
      // given
      var cooling = finishedCoolingExchange();
      var change = cooling.holdAddress(SOME_KEEPING_TRANSFER_ID, SOME_COOLDOWN_START_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(cooling));

      // when
      handlerAt(SOME_COOLDOWN_START_CLOCK).holdAddress(SOME_EXCHANGE_ID, SOME_KEEPING_TRANSFER_ID);

      // then
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldReportThatAnOperatorMustReturnTheDepositWithoutTheAddress(CapturedOutput output) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(finishedCoolingExchange()));

      // when
      handlerAt(SOME_COOLDOWN_START_CLOCK).holdAddress(SOME_EXCHANGE_ID, SOME_KEEPING_TRANSFER_ID);

      // then
      assertThat(output.getAll())
        .containsPattern("ERROR .*an operator must return the deposit exchangeId=" + SOME_EXCHANGE_ID
          + " transferId=" + SOME_KEEPING_TRANSFER_ID)
        .doesNotContain(SOME_DEPOSIT_ADDRESS);
    }

    @ParameterizedTest
    @ValueSource(strings = {SOME_KEEPING_TRANSFER_ID, SOME_TRANSFER_ID})
    void shouldWriteNothingForATransferKeepingTheAddressAfterTheFirst(String transferId) {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(addressKeptExchange()));

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).holdAddress(SOME_EXCHANGE_ID, transferId);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    private ExchangeCommandHandler handlerAt(Clock clock) {
      return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
        new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
        new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN,
        new ExchangeStateUpdater(), clock);
    }
  }

  @Nested
  class HoldingTests {

    private static final ResultWait MOVE_WAIT = new ResultWait(SOME_HOLDING_MOVE_REFERENCE, SOME_REFUND_TIMEOUT);
    private static final ResultWait POSTING_WAIT = new ResultWait(SOME_HOLDING_POSTING_REFERENCE,
      SOME_POSTING_TIMEOUT);

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
        new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
        new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(), SOME_HOLDING_MOVE_CLOCK);
    }

    @Test
    void shouldSaveTheMoveAndPublishItsRequest() {
      // given
      var pending = refundAddressMissingExchange();
      var change = pending.requestHoldingMove(SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestHoldingMove(SOME_EXCHANGE_ID, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).isEqualTo(HoldingMoveStart.requested(MOVE_WAIT));
      InOrder inOrder = Mockito.inOrder(exchanges, eventPublisher);
      then(exchanges).should(inOrder).save(change.exchange());
      then(eventPublisher).should(inOrder).publish(change.event());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopWithNothingToRefundWhenTheDepositIsNoLargerThanBothFees(CapturedOutput output) {
      // given
      var pending = refundAddressMissingExchange();
      var change = pending.stopRefundUnavailable(SOME_REFUND_REASON, SOME_HOLDING_MOVE_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestHoldingMove(SOME_EXCHANGE_ID, cryptoAmount("0.25", Asset.BTC));

      // then
      assertThat(actual).isEqualTo(HoldingMoveStart.nothingToMove());
      then(eventPublisher).should().publish(change.event());
      then(eventPublisher).shouldHaveNoMoreInteractions();
      assertThat(output.getAll()).containsPattern("INFO .*Nothing can be moved or refunded");
    }

    @Test
    void shouldAnswerTheAddressOnFileWithoutAMove() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressGivenExchange()));

      // when
      var actual = handler.requestHoldingMove(SOME_EXCHANGE_ID, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).isEqualTo(HoldingMoveStart.addressOnFile());
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingAndGiveTheWaitForAMoveRequestedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingMovingExchange()));

      // when
      var actual = handler.requestHoldingMove(SOME_EXCHANGE_ID, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).isEqualTo(HoldingMoveStart.requested(MOVE_WAIT));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingAndAnswerNothingToMoveForADepositTooSmallAgain() {
      // given
      var unavailable = refundAddressMissingExchange().stopRefundUnavailable(SOME_REFUND_REASON,
        SOME_HOLDING_MOVE_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(unavailable));

      // when
      var actual = handler.requestHoldingMove(SOME_EXCHANGE_ID, cryptoAmount("0.25", Asset.BTC));

      // then
      assertThat(actual).isEqualTo(HoldingMoveStart.nothingToMove());
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopForAnOperatorWhenTheMoveCannotBeRequested(CapturedOutput output) {
      // given
      var pending = refundAddressMissingExchange();
      var change = pending.failHoldingMoveRequest(SOME_HOLDING_MOVE_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.holdingMoveUnrequested(SOME_EXCHANGE_ID, "custody-service answered 503");

      // then
      assertThat(actual).isEqualTo(HoldingMoveStart.stopped());
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Move to the holding wallet could not be requested.*"
        + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldWriteNothingForAnUnrequestedMoveAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingMoveUnrequestedExchange()));

      // when
      var actual = handler.holdingMoveUnrequested(SOME_EXCHANGE_ID, "custody-service answered 503");

      // then
      assertThat(actual).isEqualTo(HoldingMoveStart.stopped());
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldGiveTheWaitWhenAnEarlierAttemptRequestedTheMove() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingMovingExchange()));

      // when
      var actual = handler.holdingMoveUnrequested(SOME_EXCHANGE_ID, "custody-service answered 503");

      // then
      assertThat(actual).isEqualTo(HoldingMoveStart.requested(MOVE_WAIT));
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerTheAddressOnFileForAnUnrequestedMove() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressGivenExchange()));

      // when
      var actual = handler.holdingMoveUnrequested(SOME_EXCHANGE_ID, "custody-service answered 503");

      // then
      assertThat(actual).isEqualTo(HoldingMoveStart.addressOnFile());
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldCompleteTheMove() {
      // given
      var moving = holdingMovingExchange();
      var changes = new ExchangeStateUpdater().apply(moving, moving.holdingMoveResultSteps(COMPLETED_HOLDING_MOVE,
        SOME_HOLDING_MOVE_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(moving));

      // when
      var actual = handler.applyHoldingMove(SOME_EXCHANGE_ID, COMPLETED_HOLDING_MOVE);

      // then
      assertThat(actual).isTrue();
      then(exchanges).should().save(changes.getLast().exchange());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldFailTheMoveForAnOperator(CapturedOutput output) {
      // given
      var moving = holdingMovingExchange();
      var changes = new ExchangeStateUpdater().apply(moving, moving.holdingMoveResultSteps(FAILED_HOLDING_MOVE,
        SOME_HOLDING_MOVE_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(moving));

      // when
      var actual = handler.applyHoldingMove(SOME_EXCHANGE_ID, FAILED_HOLDING_MOVE);

      // then
      assertThat(actual).isFalse();
      then(exchanges).should().save(changes.getLast().exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Move to the holding wallet failed.*"
        + SOME_HOLDING_MOVE_REFERENCE);
    }

    @Test
    void shouldWriteNothingForAMoveResultAppliedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingMovedExchange()));

      // when
      var actual = handler.applyHoldingMove(SOME_EXCHANGE_ID, COMPLETED_HOLDING_MOVE);

      // then
      assertThat(actual).isTrue();
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopForAnOperatorWhenTheMoveTimesOut(CapturedOutput output) {
      // given
      var moving = holdingMovingExchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(moving));

      // when
      handler.holdingMoveTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(moving.failHoldingMove(SOME_HOLDING_MOVE_CLOCK).exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Move to the holding wallet timed out");
    }

    @Test
    void shouldWriteNothingForAMoveTimeoutRecordedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingMoveTimedOutExchange()));

      // when
      handler.holdingMoveTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRequestTheHoldingPosting() {
      // given
      var moved = holdingMovedExchange();
      var change = moved.requestHoldingPosting(SOME_HOLDING_MOVE_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(moved));

      // when
      var actual = handler.requestHoldingPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(POSTING_WAIT);
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldWriteNothingForAHoldingPostingRequestedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingPostingExchange()));

      // when
      var actual = handler.requestHoldingPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(POSTING_WAIT);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldCompleteTheHoldingPosting() {
      // given
      var posting = holdingPostingExchange();
      var changes = new ExchangeStateUpdater().apply(posting, posting.holdingPostingSteps(PostingOutcome.POSTED,
        SOME_HOLDING_MOVE_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));

      // when
      handler.applyHoldingPosting(SOME_EXCHANGE_ID, PostingOutcome.POSTED);

      // then
      then(exchanges).should().save(changes.getLast().exchange());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldAlertAnOperatorForARefusedHoldingPosting(CapturedOutput output) {
      // given
      var posting = holdingPostingExchange();
      var changes = new ExchangeStateUpdater().apply(posting, posting.holdingPostingSteps(PostingOutcome.REFUSED,
        SOME_HOLDING_MOVE_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));

      // when
      handler.applyHoldingPosting(SOME_EXCHANGE_ID, PostingOutcome.REFUSED);

      // then
      then(exchanges).should().save(changes.getLast().exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Holding Posting refused.*" + SOME_HOLDING_POSTING_REFERENCE);
    }

    @Test
    void shouldWriteNothingForAHoldingPostingResultAppliedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingPostedExchange()));

      // when
      handler.applyHoldingPosting(SOME_EXCHANGE_ID, PostingOutcome.POSTED);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldAlertAnOperatorWhenTheHoldingPostingTimesOut(CapturedOutput output) {
      // given
      var posting = holdingPostingExchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posting));

      // when
      handler.holdingPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(posting.failHoldingPosting(SOME_HOLDING_MOVE_CLOCK).exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Holding Posting timed out");
    }

    @Test
    void shouldWriteNothingForAHoldingPostingTimeoutRecordedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingPostingFailedExchange()));

      // when
      handler.holdingPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRequestTheClaimFromTheHoldingWalletWithNoStatusChange() {
      // given
      var claimed = holdingClaimedExchange();
      var changes = new ExchangeStateUpdater().apply(claimed, claimed.refundSteps(SOME_REFUND_REASON,
        SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(claimed));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      var actual = handler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).contains(new ResultWait(SOME_HOLDING_REFUND_REFERENCE, SOME_REFUND_TIMEOUT));
      then(eventPublisher).should().publish(new RefundRequested(SOME_EXCHANGE_ID, SOME_HOLDING_REFUND_REFERENCE,
        SOME_HOLDING_REFUNDED_AMOUNT, SOME_REFUND_ADDRESS, true));
      then(eventPublisher).should(never()).publish(any(ExchangeStatusChanged.class));
    }

    @Test
    void shouldEndAClaimWithNothingToRefundWhenTheAmountMovedIsNoLargerThanTheFee() {
      // given
      var claimed = holdingClaimedExchange();
      var change = claimed.stopRefundUnavailable(SOME_REFUND_REASON, SOME_HOLDING_MOVE_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(claimed));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, SOME_MOVED_AMOUNT);

      // then
      assertThat(actual).isEmpty();
      then(eventPublisher).should().publish(change.event());
      then(eventPublisher).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldWriteNothingAndGiveTheWaitForAClaimRequestedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingRefundingExchange()));

      // when
      var actual = handler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).contains(new ResultWait(SOME_HOLDING_REFUND_REFERENCE, SOME_REFUND_TIMEOUT));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @EnumSource(value = Exchange.Stage.class, names = {"HOLDING_POSTING_COMPLETED", "HOLDING_POSTING_FAILED"})
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopAClaimFromTheHoldingWalletWhoseRefundCannotBeRequested(Exchange.Stage stage,
      CapturedOutput output) {
      // given
      var posted = stage == Exchange.Stage.HOLDING_POSTING_COMPLETED
        ? holdingPostedExchange()
        : holdingPostingFailedExchange();
      var claimed = posted.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange()
        .decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE).exchange();
      var change = claimed.failRefundRequest(SOME_REFUND_REASON, SOME_HOLDING_MOVE_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(claimed));

      // when
      var actual = handler.refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, "custody-service answered 503");

      // then
      assertThat(actual).isEmpty();
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
      assertThat(output.getAll()).containsPattern("ERROR .*Refund could not be requested");
    }
  }

  @Nested
  class RecoveryTests {

    @Test
    void shouldPostTheSweepUnderTheSecondReferenceAndAnswerItsWait() {
      // given
      var ordered = ordered(sweepPostingRefusedExchange(), SOME_RETRY_ORDER);
      var changes = new ExchangeStateUpdater().apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));
      var retried = changes.getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(retried)).willReturn(retried);

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.SWEEP_POSTING_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SOME_SWEEP_POSTING_REFERENCE + ":2",
        SOME_POSTING_TIMEOUT), 0));
      then(eventPublisher).should().publish(new SweepPostingRequested(SOME_EXCHANGE_ID,
        SOME_SWEEP_POSTING_REFERENCE + ":2", SOME_SWEPT_AMOUNT, SOME_SWEEP_FEE));
    }

    @Test
    void shouldRequestTheNextOrderAndAnswerItsNumber() {
      // given
      var ordered = ordered(orderFailedExchange(), SOME_RETRY_ORDER);
      var retried = new ExchangeStateUpdater().apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK))
        .getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(retried)).willReturn(retried);

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SECOND_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT),
        2));
    }

    @Test
    void shouldRequestAFailedPayoutUnderTheSecondReference() {
      // given
      var ordered = ordered(payoutRefusedExchange(), SOME_RETRY_ORDER);
      var retried = new ExchangeStateUpdater().apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK))
        .getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(retried)).willReturn(retried);

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SOME_PAYOUT_REFERENCE + ":2", SOME_PAYOUT_TIMEOUT),
        0));
    }

    @Test
    void shouldAnswerTheReturnWithNoWrite() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returnOrderedExchange()));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.returning());
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerASellBackForTheReturnOfAPartConvertedDeposit() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered(partConvertedExchange(),
        SOME_RETURN_ORDER)));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.sellingBack());
    }

    @Test
    void shouldWriteNothingForTheReturnOfAPartConvertedDeposit() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered(partConvertedExchange(),
        SOME_RETURN_ORDER)));

      // when
      handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerASellBackForAPartConvertedReturnAlreadyCarriedOut() {
      // given
      var ordered = ordered(partConvertedExchange(), SOME_RETURN_ORDER);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sellBackEntered(ordered).getLast()
        .exchange()));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.sellingBack());
    }

    @Test
    void shouldAnswerNoneWithoutAnOpenOrder() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweepPostingRefusedExchange()));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.SWEEP_POSTING_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.none());
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingAndAnswerTheWaitWhenCarriedOutAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(retried(sweepPostingRefusedExchange())));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.SWEEP_POSTING_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SOME_SWEEP_POSTING_REFERENCE + ":2",
        SOME_POSTING_TIMEOUT), 0));
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    static Stream<Arguments> stopsBeforeTheSweep() {
      return Stream.of(
        Arguments.of(Exchange.Stage.DEPOSIT_POSTING_FAILED, (Supplier<Exchange>) () -> postingRefusedExchange(),
          SOME_SWEEP_CLOCK, new ResultWait(SOME_POSTING_REFERENCE + ":2", SOME_POSTING_TIMEOUT)),
        Arguments.of(Exchange.Stage.DEPOSIT_SCREENING_FAILED, (Supplier<Exchange>) () -> screeningFailedExchange(),
          SOME_SWEEP_CLOCK, new ResultWait(SOME_SCREENING_REFERENCE, SOME_SCREENING_TIMEOUT)),
        Arguments.of(Exchange.Stage.SWEEP_FAILED, (Supplier<Exchange>) () -> sweepRefusedExchange(),
          SOME_SWEEP_CLOCK, new ResultWait(SOME_SWEEP_REFERENCE + ":2", SOME_SWEEP_TIMEOUT)),
        Arguments.of(Exchange.Stage.SWEEP_FAILED, (Supplier<Exchange>) () -> sweepTimedOutExchange(),
          SOME_SWEEP_CLOCK, new ResultWait(SOME_SWEEP_REFERENCE, SOME_SWEEP_TIMEOUT)),
        Arguments.of(Exchange.Stage.HOLDING_MOVE_FAILED, (Supplier<Exchange>) () -> holdingMoveRefusedExchange(),
          SOME_HOLDING_MOVE_CLOCK, new ResultWait(SOME_HOLDING_MOVE_REFERENCE + ":2", SOME_REFUND_TIMEOUT)),
        Arguments.of(Exchange.Stage.REFUND_FAILED, (Supplier<Exchange>) () -> refundRefusedExchange(),
          SOME_SWEEP_CLOCK, new ResultWait(SOME_REFUND_REFERENCE + ":2", SOME_REFUND_TIMEOUT)),
        Arguments.of(Exchange.Stage.REFUND_POSTING_FAILED, (Supplier<Exchange>) () -> refundPostingRefusedExchange(),
          SOME_SWEEP_CLOCK, new ResultWait(SOME_REFUND_POSTING_REFERENCE + ":2", SOME_POSTING_TIMEOUT)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("stopsBeforeTheSweep")
    void shouldRetryAStopBeforeTheSweepAndAnswerItsWait(Exchange.Stage stop, Supplier<Exchange> exchange,
      Clock clock, ResultWait expected) {
      // given
      var ordered = exchange.get().orderRecovery(SOME_RETRY_ORDER, clock).exchange();
      var retried = new ExchangeStateUpdater().apply(ordered, ordered.retrySteps(SOME_MARGIN, clock)).getLast()
        .exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(retried)).willReturn(retried);

      // when
      var actual = handlerAt(clock).carryOutRecovery(SOME_EXCHANGE_ID, stop);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(expected, 0));
      then(exchanges).should().save(retried);
    }

    @Test
    void shouldAnswerTheRefundFromCustodyWithNoWrite() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered(sweepRefusedExchange(),
        SOME_REFUND_ORDER)));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.refunding());
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerTheRefundOnceItsOrderWasCarriedOut() {
      // given
      var ordered = ordered(sweepRefusedExchange(), SOME_REFUND_ORDER);
      var refunding = new ExchangeStateUpdater().apply(ordered, ordered.refundSteps(RefundReason.EXCHANGE_FAILED,
        SOME_REFUND_FEE_ESTIMATE, SOME_SWEEP_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refunding));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.refunding());
      then(exchanges).shouldHaveNoMoreInteractions();
    }

    static Stream<Arguments> stepsNeverRequested() {
      return Stream.of(
        Arguments.of(Exchange.Stage.SWEEP_FAILED, (Supplier<Exchange>) () -> sweepUnrequestedExchange(),
          SOME_SWEEP_CLOCK),
        Arguments.of(Exchange.Stage.HOLDING_MOVE_FAILED, (Supplier<Exchange>) () -> holdingMoveUnrequestedExchange(),
          SOME_HOLDING_MOVE_CLOCK),
        Arguments.of(Exchange.Stage.REFUND_FAILED, (Supplier<Exchange>) () -> refundUnrequestedExchange(),
          SOME_SWEEP_CLOCK));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("stepsNeverRequested")
    void shouldCarryOutTheOrderAndRestartAStepNeverRequested(Exchange.Stage stop, Supplier<Exchange> exchange,
      Clock clock) {
      // given
      var ordered = exchange.get().orderRecovery(SOME_RETRY_ORDER, clock).exchange();
      var restarted = new ExchangeStateUpdater().apply(ordered, ordered.retrySteps(SOME_MARGIN, clock)).getLast()
        .exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(restarted)).willReturn(restarted);

      // when
      var actual = handlerAt(clock).carryOutRecovery(SOME_EXCHANGE_ID, stop);

      // then
      assertThat(actual).isEqualTo(Recovery.restarted());
      then(exchanges).should().save(restarted);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("stepsNeverRequested")
    void shouldWriteNothingAndRestartAgainWhenCarriedOutAgain(Exchange.Stage stop, Supplier<Exchange> exchange,
      Clock clock) {
      // given
      var ordered = exchange.get().orderRecovery(SOME_RETRY_ORDER, clock).exchange();
      var restarted = new ExchangeStateUpdater().apply(ordered, ordered.retrySteps(SOME_MARGIN, clock)).getLast()
        .exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(restarted));

      // when
      var actual = handlerAt(clock).carryOutRecovery(SOME_EXCHANGE_ID, stop);

      // then
      assertThat(actual).isEqualTo(Recovery.restarted());
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStayInTheSweepsStopWhenARestartedSweepCannotBeRequestedAgain(CapturedOutput output) {
      // given
      var restarted = retried(sweepUnrequestedExchange());
      var later = Clock.offset(SOME_SWEEP_CLOCK, Duration.ofMinutes(1));
      var stopped = restarted.restartFailed(later).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(restarted));

      // when
      var actual = handlerAt(later).sweepUnrequested(SOME_EXCHANGE_ID, "limits unread");

      // then
      assertThat(actual).isEmpty();
      then(exchanges).should().save(stopped);
      assertThat(stopped.retryOffered()).isTrue();
      then(eventPublisher).shouldHaveNoInteractions();
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Sweep could not be requested again, the Exchange waits for an operator exchangeId="
          + SOME_EXCHANGE_ID);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStayInTheRefundsStopWhenARestartedRefundCannotBeRequestedAgain(CapturedOutput output) {
      // given
      var restarted = retried(refundUnrequestedExchange());
      var later = Clock.offset(SOME_SWEEP_CLOCK, Duration.ofMinutes(1));
      var stopped = restarted.restartFailed(later).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(restarted));

      // when
      var actual = handlerAt(later).refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, "fee unread");

      // then
      assertThat(actual).isEmpty();
      then(exchanges).should().save(stopped);
      assertThat(stopped.retryOffered()).isTrue();
      assertThat(output.getAll()).containsPattern(
        "ERROR .*Refund could not be requested again, the Exchange waits for an operator exchangeId="
          + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldStopForAnOperatorWhenARestartedCheckRefundsAndTheRefundCannotBeRequested() {
      // given
      var restarted = retried(sweepUnrequestedExchange());
      var failed = restarted.failRefundRequest(SOME_REFUND_REASON, SOME_SWEEP_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(restarted));
      given(exchanges.save(failed)).willReturn(failed);

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, "fee unread");

      // then
      assertThat(actual).isEmpty();
      then(exchanges).should().save(failed);
      assertThat(failed.getCurrentState()).isEqualTo(Exchange.Stage.REFUND_FAILED);
    }

    @Test
    void shouldStopTheOrderedRefundWhenItCannotBeRequestedAndCarryOutTheOrder() {
      // given
      var ordered = ordered(sweepRefusedExchange(), SOME_REFUND_ORDER);
      var failed = ordered.failRefundRequest(RefundReason.EXCHANGE_FAILED, SOME_SWEEP_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(failed)).willReturn(failed);

      // when
      handlerAt(SOME_SWEEP_CLOCK).refundUnrequested(SOME_EXCHANGE_ID, RefundReason.EXCHANGE_FAILED, "fee unread");

      // then
      then(exchanges).should().save(failed);
      assertThat(failed.recoveries().getLast().isCarriedOut()).isTrue();
    }

    @Test
    void shouldStopARefundForAnAddressAfterAFailedMoveWhenItCannotBeRequested() {
      // given
      var failedMove = holdingMoveFailedWithAddressExchange();
      var failed = failedMove.failRefundRequest(SOME_REFUND_REASON, SOME_HOLDING_MOVE_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(failedMove));
      given(exchanges.save(failed)).willReturn(failed);

      // when
      handlerAt(SOME_HOLDING_MOVE_CLOCK).refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, "fee unread");

      // then
      then(exchanges).should().save(failed);
    }

    @Test
    void shouldRefundTheDepositFromTheDepositAddressAfterAFailedMove() {
      // given
      var failedMove = holdingMoveFailedWithAddressExchange();
      var refunding = new ExchangeStateUpdater().apply(failedMove, failedMove.refundSteps(SOME_REFUND_REASON,
        SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(failedMove));
      given(exchanges.save(refunding)).willReturn(refunding);

      // when
      var actual = handlerAt(SOME_HOLDING_MOVE_CLOCK).requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON,
        SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).contains(new ResultWait(SOME_REFUND_REFERENCE, SOME_REFUND_TIMEOUT));
      then(eventPublisher).should().publish(new RefundRequested(SOME_EXCHANGE_ID, SOME_REFUND_REFERENCE,
        SOME_REFUNDED_AMOUNT, OTHER_REFUND_ADDRESS, false));
    }

    static Stream<Arguments> coinsUnderWay() {
      return Stream.of(
        Arguments.of("the sweep has no result", (Supplier<Exchange>) () -> sweepTimedOutExchange()),
        Arguments.of("the sweep completed", (Supplier<Exchange>) () -> sweptExchange()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("coinsUnderWay")
    void shouldRefuseARefundFromTheDepositAddressWhileItsCoinsAreUnderWay(String name, Supplier<Exchange> exchange) {
      // given
      var underWay = exchange.get();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(underWay));

      // when / then
      assertThatThrownBy(() -> handlerAt(SOME_HOLDING_MOVE_CLOCK).requestRefund(SOME_EXCHANGE_ID,
        RefundReason.EXCHANGE_FAILED, SOME_REFUND_FEE_ESTIMATE))
        .isInstanceOf(ConcurrentChangeException.class);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWaitForAnAddressForAnOrderedRefundWithNoneOnFileAndCarryOutTheOrder() {
      // given
      var ordered = ordered(sweepRefusedWithoutRefundAddressExchange(), SOME_REFUND_ORDER);
      var change = ordered.stopWithoutRefundAddress(RefundReason.EXCHANGE_FAILED, SOME_SWEEP_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).stopWithoutRefundAddress(SOME_EXCHANGE_ID,
        RefundReason.EXCHANGE_FAILED);

      // then
      assertThat(actual).isEmpty();
      then(exchanges).should().save(change.exchange());
      then(eventPublisher).should().publish(change.event());
    }

    @Test
    void shouldMoveBackToWaitingForAnAddressWhenTheMoveWasNeverRequested() {
      // given
      var ordered = holdingMoveUnrequestedExchange().orderRecovery(SOME_RETRY_ORDER, SOME_HOLDING_MOVE_CLOCK)
        .exchange();
      var restarted = new ExchangeStateUpdater().apply(ordered, ordered.retrySteps(SOME_MARGIN,
        SOME_HOLDING_MOVE_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(restarted)).willReturn(restarted);

      // when
      handlerAt(SOME_HOLDING_MOVE_CLOCK).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.HOLDING_MOVE_FAILED);

      // then
      assertThat(restarted.getCurrentState()).isEqualTo(Exchange.Stage.REFUND_ADDRESS_MISSING);
      then(exchanges).should().save(restarted);
    }

    private ExchangeCommandHandler handlerAt(Clock clock) {
      return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
        new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
        new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN,
        new ExchangeStateUpdater(), clock);
    }
  }

  @Nested
  class VenueReturnTests {

    @Test
    void shouldRequestTheReturnAndAnswerItsWait() {
      // given
      var ordered = returnOrderedExchange();
      var returning = new ExchangeStateUpdater().apply(ordered, ordered.venueReturnSteps(SOME_SWEEP_CLOCK)).getLast()
        .exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(returning)).willReturn(returning);

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).requestVenueReturn(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).contains(new ResultWait(venueReturnReference(SOME_EXCHANGE_ID), SOME_PAYOUT_TIMEOUT));
      then(eventPublisher).should().publish(new VenueReturnRequested(SOME_EXCHANGE_ID,
        venueReturnReference(SOME_EXCHANGE_ID), SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS));
    }

    @Test
    void shouldWriteNothingWhenTheReturnIsRequestedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returningExchange()));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).requestVenueReturn(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).contains(new ResultWait(venueReturnReference(SOME_EXCHANGE_ID), SOME_PAYOUT_TIMEOUT));
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWaitForAnAddressWithNoneOnFile() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returnAddressMissingExchange()));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).requestVenueReturn(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEmpty();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldSaveACompletedReturn() {
      // given
      var returning = returningExchange();
      var returned = new ExchangeStateUpdater().apply(returning, returning.venueReturnResultSteps(COMPLETED_RETURN,
        SOME_SWEEP_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returning));
      given(exchanges.save(returned)).willReturn(returned);

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).applyVenueReturn(SOME_EXCHANGE_ID, COMPLETED_RETURN);

      // then
      assertThat(actual).isEqualTo(PayoutOutcome.COMPLETED);
    }

    @Test
    void shouldWriteNothingWhenTheReturnResultIsAppliedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returnSettledExchange(
        COMPLETED_RETURN)));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).applyVenueReturn(SOME_EXCHANGE_ID, COMPLETED_RETURN);

      // then
      assertThat(actual).isEqualTo(PayoutOutcome.COMPLETED);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopATimedOutReturn() {
      // given
      var returning = returningExchange();
      var timedOut = returning.failVenueReturn(SOME_SWEEP_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returning));

      // when
      handlerAt(SOME_SWEEP_CLOCK).venueReturnTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(timedOut);
    }

    @Test
    void shouldWriteNothingWhenTheReturnTimesOutAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returnTimedOutExchange()));

      // when
      handlerAt(SOME_SWEEP_CLOCK).venueReturnTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRequestTheReturnPosting() {
      // given
      var returned = returnSettledExchange(COMPLETED_RETURN);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returned));

      // when
      var actual = handlerAt(SOME_SWEEP_CLOCK).requestVenueReturnPosting(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(new ResultWait(venueReturnPostingReference(SOME_EXCHANGE_ID),
        SOME_POSTING_TIMEOUT));
      then(eventPublisher).should().publish(new VenueReturnPostingRequested(SOME_EXCHANGE_ID,
        venueReturnPostingReference(SOME_EXCHANGE_ID), SOME_RETURNED, SOME_RETURN_FEE,
        SOME_RETURN_LEFTOVER));
    }

    @Test
    void shouldWriteNothingWhenTheReturnPostingIsRequestedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returnPostingExchange(
        COMPLETED_RETURN)));

      // when
      handlerAt(SOME_SWEEP_CLOCK).requestVenueReturnPosting(SOME_EXCHANGE_ID);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheReturnPostingResultIsAppliedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returnPostedExchange()));

      // when
      handlerAt(SOME_SWEEP_CLOCK).applyVenueReturnPosting(SOME_EXCHANGE_ID, PostingOutcome.POSTED);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheReturnPostingTimesOutAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returnPostingFailedExchange()));

      // when
      handlerAt(SOME_SWEEP_CLOCK).venueReturnPostingTimedOut(SOME_EXCHANGE_ID);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    private ExchangeCommandHandler handlerAt(Clock clock) {
      return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
        new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
        new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN,
        new ExchangeStateUpdater(), clock);
    }
  }

  @Nested
  @ExtendWith(OutputCaptureExtension.class)
  class ExtraDepositTests {

    @Test
    void shouldSaveAHeldScreeningAndPublishNothing() {
      // given
      var screening = withScreeningCooldownDeposit(finishedCoolingExchange());
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      var expected = new ExchangeStateUpdater().apply(screening, screening.extraDepositScreenedSteps(
        EXTRA_TRANSFER_ID, cooldownScreeningReference(screening), ScreeningDecision.HOLD, RefundFeeQuote.NOT_READ,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK))
        .getLast().exchange();
      given(exchanges.save(expected)).willReturn(expected);

      // when
      handlerAt(SOME_COOLDOWN_START_CLOCK).applyExtraDepositScreening(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
        cooldownScreeningReference(screening), ScreeningDecision.HOLD, RefundFeeQuote.NOT_READ);

      // then
      assertThat(expected.requireExtraDeposit(EXTRA_TRANSFER_ID).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.SCREENING_HELD);
      then(exchanges).should().save(expected);
    }

    @Test
    void shouldRequestTheRefundScreeningOnceWhenTheNextStepRunsTwice() {
      // given
      var screened = withScreenedCooldownDeposit(finishedCoolingExchange());
      var changes = new ExchangeStateUpdater().apply(screened,
        screened.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));
      var refunding = changes.getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened), Optional.of(refunding));
      given(exchanges.save(refunding)).willReturn(refunding);

      // when
      handlerAt(SOME_COOLDOWN_START_CLOCK).nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);
      handlerAt(SOME_COOLDOWN_START_CLOCK).nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      then(exchanges).should().save(refunding);
      then(eventPublisher).should().publish(new AddressScreeningRequested(SOME_EXCHANGE_ID,
        cooldownRefundScreeningReference(screened, 1), Asset.BTC, SOME_REFUND_ADDRESS));
      shouldHavePublishedOnly(changes);
    }

    private void shouldHavePublishedOnly(List<ExchangeChangeResult> changes) {
      var published = new ArrayList<@Nullable StateChangedEvent>();
      changes.forEach(change -> published.add(change.event()));
      published.stream().distinct().forEach(event -> then(eventPublisher)
        .should(times(Collections.frequency(published, event))).publish(event));
      then(eventPublisher).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldRequestTheRefundOnceWhenTheProceedForTheRefundAddressIsAppliedTwice() {
      // given
      var screening = withRefundScreeningCooldownDeposit(finishedCoolingExchange());
      var fee = RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE);
      var reference = cooldownRefundScreeningReference(screening, 1);
      var changes = new ExchangeStateUpdater().apply(screening, screening.extraDepositScreenedSteps(EXTRA_TRANSFER_ID,
        reference, ScreeningDecision.PROCEED, fee, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK));
      var refunding = changes.getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening), Optional.of(refunding));
      given(exchanges.save(refunding)).willReturn(refunding);

      // when
      handlerAt(SOME_COOLDOWN_START_CLOCK).applyExtraDepositScreening(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference,
        ScreeningDecision.PROCEED, fee);
      handlerAt(SOME_COOLDOWN_START_CLOCK).applyExtraDepositScreening(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference,
        ScreeningDecision.PROCEED, fee);

      // then
      then(exchanges).should().save(refunding);
      then(eventPublisher).should().publish(new ExtraDepositReturnRequested(SOME_EXCHANGE_ID,
        refunding.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow(), EXTRA_TRANSFER_ID,
        screening.depositAddress(), SOME_REFUND_ADDRESS,
        Objects.requireNonNull(refunding.requireExtraDeposit(EXTRA_TRANSFER_ID).depositReturn()).amount()));
      shouldHavePublishedOnly(changes);
    }

    @Test
    void shouldStopTheRefundOnceAndReportItAtErrorWhenTheRefundAddressIsRefusedTwice(CapturedOutput output) {
      // given
      var screening = withRefundScreeningCooldownDeposit(finishedCoolingExchange());
      var reference = cooldownRefundScreeningReference(screening, 1);
      var changes = new ExchangeStateUpdater().apply(screening, screening.extraDepositScreenedSteps(EXTRA_TRANSFER_ID,
        reference, ScreeningDecision.REFUSE, RefundFeeQuote.NOT_READ, SOME_ADDRESS_COOLDOWN,
        SOME_COOLDOWN_START_CLOCK));
      var stopped = changes.getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening), Optional.of(stopped));
      given(exchanges.save(stopped)).willReturn(stopped);

      // when
      handlerAt(SOME_COOLDOWN_START_CLOCK).applyExtraDepositScreening(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference,
        ScreeningDecision.REFUSE, RefundFeeQuote.NOT_READ);
      handlerAt(SOME_COOLDOWN_START_CLOCK).applyExtraDepositScreening(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference,
        ScreeningDecision.REFUSE, RefundFeeQuote.NOT_READ);

      // then
      then(exchanges).should().save(stopped);
      shouldHavePublishedOnly(changes);
      assertThat(output).containsOnlyOnce("ERROR").contains("Screening holds or refuses the Refund Address");
    }

    @Test
    void shouldChangeNothingForAScreeningDecisionAgain() {
      // given
      var screened = withScreenedCooldownDeposit(finishedCoolingExchange());
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));

      // when
      handlerAt(SOME_COOLDOWN_START_CLOCK).applyExtraDepositScreening(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
        cooldownScreeningReference(screened), ScreeningDecision.PROCEED, RefundFeeQuote.NOT_READ);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldReleaseTheAddressOnceAfterTheRestartedCooldown() {
      // given
      var restarted = withRefundedCooldownDeposit(finishedCoolingExchange(), SOME_COOLDOWN_START_CLOCK);
      var end = Objects.requireNonNull(restarted.depositAddressCooldown()).endsAt();
      var atEnd = Clock.fixed(end, ZoneOffset.UTC);
      var expected = restarted.releaseAddressAfterCooldown(end, atEnd).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(restarted), Optional.of(expected));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      handlerAt(atEnd).releaseAddressAfterCooldown(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, end);
      handlerAt(atEnd).releaseAddressAfterCooldown(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, end);

      // then
      then(exchanges).should().save(expected);
      then(eventPublisher).should().publish(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));
    }

    @Test
    void shouldWriteNothingAtTheOldEndOnceACooldownDepositMovedIt() {
      // given
      var restarted = withRefundedCooldownDeposit(finishedCoolingExchange(), SOME_COOLDOWN_END_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(restarted));

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).releaseAddress(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldSaveTheMoveOfAWaitingDepositToTheHoldingWallet() {
      // given
      var waiting = withWaitingCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());
      var fee = RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE);
      var expected = new ExchangeStateUpdater().apply(waiting, waiting.extraDepositHoldingMoveSteps(EXTRA_TRANSFER_ID,
        fee, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(waiting));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      handlerAt(SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK).moveExtraDepositToHolding(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, fee);

      // then
      then(exchanges).should().save(expected);
    }

    @Test
    void shouldPublishTheMoveRequestOfAWaitingDeposit() {
      // given
      var waiting = withWaitingCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());
      var fee = RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE);
      var moving = new ExchangeStateUpdater().apply(waiting, waiting.extraDepositHoldingMoveSteps(EXTRA_TRANSFER_ID,
        fee, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(waiting));
      given(exchanges.save(moving)).willReturn(moving);

      // when
      handlerAt(SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK).moveExtraDepositToHolding(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, fee);

      // then
      then(eventPublisher).should().publish(new HoldingMoveRequested(SOME_EXCHANGE_ID,
        moving.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow(),
        Objects.requireNonNull(moving.requireExtraDeposit(EXTRA_TRANSFER_ID).holdingMove()).amount()));
    }

    @Test
    void shouldWriteNothingWhenTheWakeUpFindsTheDepositAlreadyMoving() {
      // given
      var waiting = withWaitingCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());
      var fee = RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE);
      var moving = new ExchangeStateUpdater().apply(waiting, waiting.extraDepositHoldingMoveSteps(EXTRA_TRANSFER_ID,
        fee, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(moving));

      // when
      handlerAt(SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK).moveExtraDepositToHolding(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, fee);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldTellTheWaitingDepositWhenTheGuestGivesARefundAddress() {
      // given
      var waiting = withWaitingCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());
      var given = waiting.giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(waiting));
      given(exchanges.save(given)).willReturn(given);

      // when
      handlerAt(SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK).giveRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS,
        SOME_REFUND_ADDRESS_KEY);

      // then
      then(eventPublisher).should().publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
    }

    private static final String CLOSE_KEY = "6e2d1f3a-4b5c-4d6e-9f7a-8b9c0d1e2f3a";

    private ExchangeCommandHandler handlerAt(Clock clock) {
      return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT), new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT),
        new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT), SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT),
        new RefundTimeout(SOME_REFUND_TIMEOUT), SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN,
        new ExchangeStateUpdater(), clock);
    }

    private static Exchange last(Exchange exchange, List<Function<Exchange, ExchangeChangeResult>> steps) {
      return new ExchangeStateUpdater().apply(exchange, steps).getLast().exchange();
    }

    private static Exchange opened(Exchange exchange, int confirmations) {
      return last(exchange, exchange.depositSteps(wrongAssetSeen(confirmations), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));
    }

    private static Exchange postingTriggered() {
      var opened = opened(createdExchange(), 12);
      return last(opened, opened.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_ADDRESS_COOLDOWN,
        SOME_DEPOSIT_CLOCK));
    }

    private static String awaited(Exchange exchange) {
      return exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    }

    private static Exchange posted() {
      var triggered = postingTriggered();
      return last(triggered, triggered.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));
    }

    private static Exchange returnTriggered() {
      var posted = posted();
      var order = new ExtraDepositOrder(ExtraDepositOrderKind.RETURN, CLOSE_KEY, SOME_REFUND_ADDRESS, "Mistake",
        "ops-alice", cryptoAmount("0.002", Asset.ETH), SOME_DEPOSIT_TIME, false);
      var ordered = posted
        .orderExtraDeposit(posted.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId(), order, SOME_DEPOSIT_CLOCK)
        .exchange();
      return last(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));
    }

    @Test
    void shouldOpenACooldownRecordForAnotherTransferAfterTheExchangeFinished() {
      // given
      var finished = payoutPostedExchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(finished));
      var expected = last(finished, finished.depositSteps(sameAssetSeen(3), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      var actual = handlerAt(SOME_DEPOSIT_CLOCK).recordLaterDeposit(SOME_EXCHANGE_ID, sameAssetSeen(3));

      // then
      assertThat(actual).isEqualTo(new LaterDeposit(false));
      assertThat(expected.requireExtraDeposit(EXTRA_TRANSFER_ID).kind()).isEqualTo(ExtraDeposit.Kind.COOLDOWN);
      assertThat(expected.status()).isEqualTo(Exchange.Status.FINISHED);
      then(exchanges).should().save(expected);
      then(eventPublisher).should().publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
    }

    @Test
    void shouldOpenARecordForALaterDepositInAnotherAsset() {
      // given
      var finished = payoutPostedExchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(finished));
      var expected = opened(finished, 0);
      given(exchanges.save(expected)).willReturn(expected);

      // when
      var actual = handlerAt(SOME_DEPOSIT_CLOCK).recordLaterDeposit(SOME_EXCHANGE_ID, wrongAssetSeen(0));

      // then
      assertThat(actual).isEqualTo(new LaterDeposit(false));
      then(exchanges).should().save(expected);
      then(eventPublisher).should().publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
    }

    @Test
    void shouldRequestTheDepositPostingOnceConfirmedAndAwaitIt() {
      // given
      var confirmed = opened(createdExchange(), 12);
      var expected = last(confirmed, confirmed.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmed));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      var actual = handlerAt(SOME_DEPOSIT_CLOCK).nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(ExtraDepositStep.waitingFor(new ResultWait(awaited(expected),
        SOME_POSTING_TIMEOUT)));
      then(eventPublisher).should().publish(new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, awaited(expected),
        ExtraDeposit.DEPOSIT_RECEIVED, List.of(
          new com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry(
            com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount.CUSTODY,
            com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide.DEBIT, cryptoAmount("1.25", Asset.ETH)),
          new com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry(
            com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount.OWED_TO_GUESTS,
            com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide.CREDIT, cryptoAmount("1.25", Asset.ETH)))));
    }

    @Test
    void shouldWriteNothingWhenTheNextStepIsAskedAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(postingTriggered()));

      // when
      var actual = handlerAt(SOME_DEPOSIT_CLOCK).nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      assertThat(actual.awaited()).isNotNull();
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWaitForAChangeOnceThePostingIsDone() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted()));

      // when
      var actual = handlerAt(SOME_DEPOSIT_CLOCK).nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(ExtraDepositStep.WAITING_FOR_A_CHANGE);
    }

    @Test
    void shouldAnswerSettledForADroppedDeposit() {
      // given
      var dropped = last(opened(createdExchange(), 0), opened(createdExchange(), 0).dropExtraDepositSteps(
        EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(dropped));

      // when
      var actual = handlerAt(SOME_DEPOSIT_CLOCK).nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      assertThat(actual).isEqualTo(ExtraDepositStep.SETTLED);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldSaveThePostedDepositAndWriteNothingForTheSameResultAgain() {
      // given
      var triggered = postingTriggered();
      var posted = last(triggered, triggered.extraDepositPostedSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(triggered), Optional.of(posted));
      given(exchanges.save(posted)).willReturn(posted);
      var handler = handlerAt(SOME_DEPOSIT_CLOCK);

      // when
      handler.applyExtraDepositPosting(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, awaited(triggered), PostingOutcome.POSTED);
      handler.applyExtraDepositPosting(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, awaited(triggered), PostingOutcome.POSTED);

      // then
      then(exchanges).should(times(1)).save(posted);
    }

    private Exchange returned() {
      var triggered = returnTriggered();
      return last(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, awaited(triggered),
        new TransferResult(TransferOutcome.COMPLETED, "0xreturn", null), SOME_DEPOSIT_CLOCK));
    }

    private WriteOffDue dropLossOf(Exchange exchange) {
      return new WriteOffDue(SOME_EXCHANGE_ID, extraDepositDropLoss(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
        exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).amount()));
    }

    private List<StateChangedEvent> published() {
      var events = ArgumentCaptor.forClass(StateChangedEvent.class);
      then(eventPublisher).should(atLeast(0)).publish(events.capture());
      return events.getAllValues();
    }

    @Test
    void shouldRecordTheWriteOffOfADropAfterTheReturnWentOutAndRequestNoPosting(CapturedOutput output) {
      // given
      var returned = returned();
      var dropped = last(returned, returned.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returned));
      given(exchanges.save(dropped)).willReturn(dropped);

      // when
      handlerAt(SOME_DEPOSIT_CLOCK).dropExtraDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      then(exchanges).should().save(dropped);
      assertThat(published()).filteredOn(WriteOffDue.class::isInstance).containsExactly(dropLossOf(dropped));
      assertThat(published()).noneMatch(ExtraDepositPostingRequested.class::isInstance);
      assertThat(output.getAll()).containsPattern("ERROR .*Extra deposit dropped after its return was sent; a "
        + "write-off of its loss is recorded for an operator's approval exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldChangeNothingForADropOfAReturnedRecordReportedAgain() {
      // given
      var returned = returned();
      var dropped = last(returned, returned.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(dropped));

      // when
      handlerAt(SOME_DEPOSIT_CLOCK).dropExtraDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRecordTheWriteOffWhenTheReturnCompletesAfterTheDrop() {
      // given
      var triggered = returnTriggered();
      var reference = awaited(triggered);
      var dropped = last(triggered, triggered.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
      var result = new TransferResult(TransferOutcome.COMPLETED, "0xreturn", null);
      var completed = last(dropped, dropped.extraDepositTransferSteps(EXTRA_TRANSFER_ID, reference, result,
        SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(dropped));
      given(exchanges.save(completed)).willReturn(completed);

      // when
      handlerAt(SOME_DEPOSIT_CLOCK).applyExtraDepositTransfer(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference, result);

      // then
      then(exchanges).should().save(completed);
      assertThat(published()).filteredOn(WriteOffDue.class::isInstance).containsExactly(dropLossOf(completed));
    }

    @Test
    void shouldChangeNothingForAReturnResultAppliedAgainToADroppedRecord() {
      // given
      var triggered = returnTriggered();
      var reference = awaited(triggered);
      var dropped = last(triggered, triggered.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
      var result = new TransferResult(TransferOutcome.COMPLETED, "0xreturn", null);
      var completed = last(dropped, dropped.extraDepositTransferSteps(EXTRA_TRANSFER_ID, reference, result,
        SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(completed));

      // when
      handlerAt(SOME_DEPOSIT_CLOCK).applyExtraDepositTransfer(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference, result);

      // then
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRecordNoWriteOffForADropWhileTheReturnIsInFlight() {
      // given
      var triggered = returnTriggered();
      var dropped = last(triggered, triggered.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(triggered));
      given(exchanges.save(dropped)).willReturn(dropped);

      // when
      handlerAt(SOME_DEPOSIT_CLOCK).dropExtraDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      then(exchanges).should().save(dropped);
      assertThat(published()).noneMatch(WriteOffDue.class::isInstance);
    }

    @Test
    void shouldRecordNoWriteOffForAReturnThatFailsAfterTheDrop() {
      // given
      var triggered = returnTriggered();
      var reference = awaited(triggered);
      var dropped = last(triggered, triggered.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
      var result = new TransferResult(TransferOutcome.FAILED, null, null);
      var failed = last(dropped, dropped.extraDepositTransferSteps(EXTRA_TRANSFER_ID, reference, result,
        SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(dropped));
      given(exchanges.save(failed)).willReturn(failed);

      // when
      handlerAt(SOME_DEPOSIT_CLOCK).applyExtraDepositTransfer(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference, result);

      // then
      then(exchanges).should().save(failed);
      assertThat(published()).noneMatch(WriteOffDue.class::isInstance);
    }

    @Test
    void shouldRequestTheReturnsPostingOnceTheReturnCompletes() {
      // given
      var triggered = returnTriggered();
      var reference = awaited(triggered);
      var result = new TransferResult(TransferOutcome.COMPLETED, "0xreturn", cryptoAmount("0.0015", Asset.ETH));
      var expected = last(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, reference, result,
        SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(triggered));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      handlerAt(SOME_DEPOSIT_CLOCK).applyExtraDepositTransfer(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference, result);

      // then
      then(exchanges).should().save(expected);
      assertThat(expected.requireExtraDeposit(EXTRA_TRANSFER_ID).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.RETURN_POSTING_TRIGGERED);
    }

    @Test
    void shouldMarkTheDepositDelayedOnceAndLogForAnOperator(CapturedOutput output) {
      // given
      var triggered = postingTriggered();
      var reference = awaited(triggered);
      var delayed = triggered.extraDepositTimedOut(EXTRA_TRANSFER_ID, reference).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(triggered), Optional.of(delayed));
      var handler = handlerAt(SOME_DEPOSIT_CLOCK);

      // when
      handler.extraDepositTimedOut(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference);
      handler.extraDepositTimedOut(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference);

      // then
      then(exchanges).should(times(1)).save(delayed);
      assertThat(output).contains("ERROR").contains("No result for the extra deposit's step in time");
    }

    @Test
    void shouldAlertAnOperatorToTheDropOfARecordTheyClosed(CapturedOutput output) {
      // given
      var posted = withPostedExtraDeposit(createdExchange());
      var depositId = posted.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var ordered = posted.orderExtraDeposit(depositId, new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE,
        "close-1", null, "Returned by hand", "ops-alice", null, SOME_DEPOSIT_TIME, false), SOME_DEPOSIT_CLOCK)
        .exchange();
      var closed = last(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID,
        SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK));
      var dropped = last(closed, closed.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(closed));
      given(exchanges.save(dropped)).willReturn(dropped);

      // when
      handlerAt(SOME_DEPOSIT_CLOCK).dropExtraDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      assertThat(output).contains("ERROR").contains("Extra deposit dropped after an operator closed it");
    }

    @Test
    void shouldReopenARecordClosedWhileConfirmingOnceAndAlertAnOperator(CapturedOutput output) {
      // given
      var closed = withClosedConfirmingExtraDeposit(finishedCoolingExchange());
      var reopened = last(closed, closed.depositSteps(wrongAssetSeen(12), REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_COOLDOWN_END_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(closed), Optional.of(reopened));
      given(exchanges.save(reopened)).willReturn(reopened);
      var handler = handlerAt(SOME_COOLDOWN_END_CLOCK);
      var amount = wrongAssetSeen(12).amount();
      var posting = new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, SOME_EXCHANGE_ID + ":X"
        + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID) + ":DEPOSIT:1", ExtraDeposit.DEPOSIT_RECEIVED,
        List.of(
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, amount),
          new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.CREDIT, amount)));
      var changed = new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // when
      handler.recordDeposit(SOME_EXCHANGE_ID, wrongAssetSeen(12));
      handler.recordDeposit(SOME_EXCHANGE_ID, wrongAssetSeen(12));

      // then
      then(exchanges).should(times(1)).save(reopened);
      then(eventPublisher).should(times(1)).publish(posting);
      then(eventPublisher).should(never()).publish(changed);
      assertThat(output).contains("ERROR").contains("Extra deposit confirmed after an operator closed it");
    }

    @ParameterizedTest
    @EnumSource(PostingOutcome.class)
    void shouldApplyTheDepositPostingResultOfAReopenedRecord(PostingOutcome outcome) {
      // given
      var reopened = withReopenedExtraDeposit(finishedCoolingExchange());
      var reference = reopened.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
      var expected = last(reopened, reopened.extraDepositPostedSteps(EXTRA_TRANSFER_ID, reference, outcome,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_END_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(reopened));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).applyExtraDepositPosting(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference,
        outcome);

      // then
      then(exchanges).should().save(expected);
    }

    @Test
    void shouldDropARecordClosedWhileConfirmingWithNoPosting(CapturedOutput output) {
      // given
      var closed = withClosedConfirmingExtraDeposit(finishedCoolingExchange());
      var dropped = last(closed, closed.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_COOLDOWN_END_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(closed));
      given(exchanges.save(dropped)).willReturn(dropped);

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).dropExtraDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      then(exchanges).should().save(dropped);
      assertThat(mockingDetails(eventPublisher).getInvocations().stream().map(each -> each.getArgument(0))
        .filter(Objects::nonNull).toList()).isEmpty();
      assertThat(output).contains("closed it while confirming; nothing was posted")
        .doesNotContain("its deposit Posting is reversed");
    }

    @Test
    void shouldAlertAnOperatorToTheDropOfAReopenedRecord(CapturedOutput output) {
      // given
      var posted = withReopenedExtraDepositPosted(finishedCoolingExchange(), PostingOutcome.POSTED);
      var dropped = last(posted, posted.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_COOLDOWN_END_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
      given(exchanges.save(dropped)).willReturn(dropped);

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).dropExtraDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      assertThat(output).contains("ERROR").contains("Extra deposit dropped after a late confirmation reopened it");
    }

    @ParameterizedTest
    @EnumSource(PostingOutcome.class)
    void shouldLogTheDepositPostingResultOfAReopenedRecordThatDropped(PostingOutcome outcome, CapturedOutput output) {
      // given
      var reopened = withReopenedExtraDeposit(finishedCoolingExchange());
      var dropped = last(reopened, reopened.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_COOLDOWN_END_CLOCK));
      var reference = dropped.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
      var expected = last(dropped, dropped.extraDepositPostedSteps(EXTRA_TRANSFER_ID, reference, outcome,
        SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_END_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(dropped));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).applyExtraDepositPosting(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference,
        outcome);

      // then
      assertThat(output).doesNotContain("an operator must retry it").contains(outcome == PostingOutcome.POSTED
        ? "Deposit Posting recorded for a reopened extra deposit whose transfer dropped"
        : "refused the deposit Posting of a dropped extra deposit; nothing was posted");
    }

    @Test
    void shouldNotAlertAtTheDropOfAReopenedRecordStillAwaitingItsPosting(CapturedOutput output) {
      // given
      var reopened = withReopenedExtraDeposit(finishedCoolingExchange());
      var dropped = last(reopened, reopened.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_COOLDOWN_END_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(reopened));
      given(exchanges.save(dropped)).willReturn(dropped);

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).dropExtraDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      assertThat(output).contains("its deposit Posting's result decides what an operator must reconcile")
        .doesNotContain("ERROR");
    }

    @Test
    void shouldDropTheRecordAndSignalItsWorkflowOnce() {
      // given
      var opened = opened(createdExchange(), 0);
      var dropped = last(opened, opened.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(opened), Optional.of(dropped));
      given(exchanges.save(dropped)).willReturn(dropped);
      var handler = handlerAt(SOME_DEPOSIT_CLOCK);

      // when
      handler.dropExtraDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);
      handler.dropExtraDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

      // then
      then(exchanges).should(times(1)).save(dropped);
      then(eventPublisher).should(times(1)).publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
      then(eventPublisher).should(times(1)).publish(new ExchangeStatusChanged(SOME_EXCHANGE_ID,
        Exchange.Status.WAITING, SOME_DEPOSIT_TIME));
    }

    @Test
    void shouldHoldTheAddressForAnOpenRecordAtTheCooldownsEnd(CapturedOutput output) {
      // given
      var cooling = opened(finishedCoolingExchange(), 0);
      var held = cooling.releaseAddress(SOME_COOLDOWN_END_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(cooling));

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).releaseAddress(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should().save(held);
      then(eventPublisher).should().publish(null);
      assertThat(output).contains("Deposit Address kept for an open extra deposit");
    }

    @Test
    void shouldWriteNothingWhenTheReleaseIsRetriedAfterTheAddressWasHeld(CapturedOutput output) {
      // given
      var held = opened(finishedCoolingExchange(), 0).releaseAddress(SOME_COOLDOWN_END_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).releaseAddress(SOME_EXCHANGE_ID);

      // then
      then(exchanges).should(never()).save(any());
      then(eventPublisher).shouldHaveNoInteractions();
      assertThat(output).contains("Deposit Address already kept for an open extra deposit");
    }
  }

  @Nested
  class RefundScreeningTests {

    private static final Clock LATER = Clock.fixed(SOME_REFUND_SCREENING_DECISION_TIME.plusSeconds(60),
      ZoneOffset.UTC);

    private ExchangeCommandHandler handlerAt(Clock clock) {
      return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(), clock);
    }

    @Test
    void shouldSaveTheScreeningAndPublishItsRequestInOrder() {
      // given
      var screened = screenedExchange();
      var changes = refundScreeningEntered(screened);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_REASON);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.screening(new ResultWait(SOME_REFUND_SCREENING_REFERENCE,
        SOME_SCREENING_TIMEOUT)));
      then(exchanges).should().save(changes.getLast().exchange());
      then(eventPublisher).should(inOrder).publish(changes.getFirst().event());
      then(eventPublisher).should(inOrder).publish(changes.getLast().event());
    }

    @Test
    void shouldWriteNothingWhenTheScreeningOfTheAddressOnFileWasAlreadyRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundScreeningExchange()));

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_REASON);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.screening(new ResultWait(SOME_REFUND_SCREENING_REFERENCE,
        SOME_SCREENING_TIMEOUT)));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerTheRefundsWaitOnceTheScreenedRefundWasRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedRefundingExchange()));

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_REASON);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.refundRequested(new ResultWait(SOME_REFUND_REFERENCE,
        SOME_REFUND_TIMEOUT)));
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWaitForARefundAddressWithNoneOnFile() {
      // given
      var screened = screenedExchangeWithoutRefundAddress();
      var change = screened.stopWithoutRefundAddress(SOME_REFUND_REASON, SOME_REFUND_SCREENING_CLOCK);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_REASON);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.none());
      then(exchanges).should().save(change.exchange());
    }

    @Test
    void shouldScreenTheOperatorsAddressUnderTheNextNumber() {
      // given
      var given = refundScreeningStoppedExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
      var changes = refundScreeningEntered(given);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(given));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_REASON);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.screening(new ResultWait(SECOND_REFUND_SCREENING_REFERENCE,
        SOME_SCREENING_TIMEOUT)));
      then(eventPublisher).should().publish(changes.getLast().event());
    }

    @Test
    void shouldSaveTheRefundAndPublishItsRequestOnAProceed() {
      // given
      var screening = refundScreeningExchange();
      var changes = refundScreeningDecided(screening, ScreeningDecision.PROCEED);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_DECISION_CLOCK).applyRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).isEqualTo(RefundScreeningEnd.refundRequested(new ResultWait(SOME_REFUND_REFERENCE,
        SOME_REFUND_TIMEOUT)));
      then(exchanges).should().save(changes.getLast().exchange());
      changes.forEach(change -> then(eventPublisher).should(inOrder).publish(change.event()));
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopForAnOperatorOnAnyOtherDecision(ScreeningDecision decision, CapturedOutput output) {
      // given
      var screening = refundScreeningExchange();
      var change = refundScreeningDecided(screening, decision).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_DECISION_CLOCK).applyRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE, decision, null);

      // then
      assertThat(actual).isEqualTo(RefundScreeningEnd.stopped());
      then(exchanges).should().save(change.exchange());
      assertThat(output.getAll()).containsPattern("ERROR .*Refund Address screening stopped the refund, the Exchange "
        + "waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldAnswerUnavailableWhenTheFeeLeavesNothingToSend() {
      // given
      var screening = refundScreeningExchange();
      var fee = cryptoAmount("0.6", Asset.BTC);
      var changes = new ExchangeStateUpdater().apply(screening, screening.refundScreeningDecisionSteps(
        SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED, fee, SOME_REFUND_SCREENING_DECISION_CLOCK));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_DECISION_CLOCK).applyRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED, fee);

      // then
      assertThat(actual).isEqualTo(RefundScreeningEnd.unavailable());
    }

    @Test
    void shouldWriteNothingWhenTheProceedWasAlreadyApplied() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedRefundingExchange()));

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_DECISION_CLOCK).applyRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).isEqualTo(RefundScreeningEnd.refundRequested(new ResultWait(SOME_REFUND_REFERENCE,
        SOME_REFUND_TIMEOUT)));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldWriteNothingWhenTheRefusalWasAlreadyApplied() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundScreeningStoppedExchange()));

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_DECISION_CLOCK).applyRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.REFUSE, null);

      // then
      assertThat(actual).isEqualTo(RefundScreeningEnd.stopped());
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldIgnoreAProceedForAnEarlierReference() {
      // given
      var second = refundScreeningEntered(refundScreeningStoppedExchange().setRefundAddress(
        SOME_REFUND_ADDRESS_ORDER).exchange()).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(second));

      // when
      var actual = handlerAt(LATER).applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
        ScreeningDecision.PROCEED, SOME_REFUND_FEE_ESTIMATE);

      // then
      assertThat(actual).isEqualTo(RefundScreeningEnd.ignored());
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopForAnOperatorWhenTheScreeningTimesOut(CapturedOutput output) {
      // given
      var screening = refundScreeningExchange();
      var timedOut = new ExchangeStateUpdater().apply(screening, screening.refundScreeningTimeoutSteps(
        SOME_REFUND_SCREENING_REFERENCE, SOME_REFUND_SCREENING_DECISION_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(timedOut)).willReturn(timedOut);

      // when
      handlerAt(SOME_REFUND_SCREENING_DECISION_CLOCK).refundScreeningTimedOut(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE);

      // then
      then(exchanges).should().save(timedOut);
      assertThat(output.getAll()).containsPattern("ERROR .*Refund Address screening timed out, the Exchange waits "
        + "for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldWriteNothingWhenTheScreeningTimeoutWasAlreadyRecorded() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundScreeningTimedOutExchange()));

      // when
      handlerAt(SOME_REFUND_SCREENING_DECISION_CLOCK).refundScreeningTimedOut(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE);

      // then
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandlerTest#screeningStages")
    void shouldStopInRefundFailedWhenTheRefundCannotBeRequestedFromAScreeningStage(Exchange screening) {
      // given
      var change = screening.failRefundRequest(SOME_REFUND_REASON, LATER);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      handlerAt(LATER).refundUnrequested(SOME_EXCHANGE_ID, SOME_REFUND_REASON, "fee estimate refused");

      // then
      then(exchanges).should().save(change.exchange());
    }

    @Test
    void shouldRetryTheStoppedScreeningUnderTheNextNumber() {
      // given
      var orderedRetry = refundScreeningStoppedExchange().orderRecovery(SOME_RETRY_ORDER, LATER).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(orderedRetry));
      given(exchanges.save(any(Exchange.class))).willAnswer(invocation -> invocation.getArgument(0));

      // when
      var actual = handlerAt(LATER).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.REFUND_SCREENING_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SECOND_REFUND_SCREENING_REFERENCE,
        SOME_SCREENING_TIMEOUT), 0));
    }

    @Test
    void shouldAnswerTheRetriedScreeningAgainWithNoWrite() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
        .willReturn(Optional.of(retriedAt(refundScreeningStoppedExchange(), LATER)));

      // when
      var actual = handlerAt(LATER).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.REFUND_SCREENING_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SECOND_REFUND_SCREENING_REFERENCE,
        SOME_SCREENING_TIMEOUT), 0));
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRestartAScreenedRefundsRetryWithAScreening() {
      // given
      var orderedRetry = screenedRefundFailedExchange().orderRecovery(SOME_RETRY_ORDER, LATER).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(orderedRetry));
      given(exchanges.save(any(Exchange.class))).willAnswer(invocation -> invocation.getArgument(0));

      // when
      var actual = handlerAt(LATER).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.REFUND_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.restarted());
    }

    @Test
    void shouldAnswerTheRetryOfATimedOutScreenedRefundAgainAsRetriedUnderTheSameReference() {
      // given
      var timedOut = screenedRefundingExchange().failRefund(LATER).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(retriedAt(timedOut, LATER)));

      // when
      var actual = handlerAt(LATER).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.REFUND_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SOME_REFUND_REFERENCE, SOME_REFUND_TIMEOUT), 0));
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerTheRestartAgainWithNoWriteOnceTheRetryIsScreened() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
        .willReturn(Optional.of(retriedAt(screenedRefundFailedExchange(), LATER)));

      // when
      var actual = handlerAt(LATER).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.REFUND_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.restarted());
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  @Nested
  class VenueReturnScreeningTests {

    private static final Clock LATER = Clock.fixed(SOME_REFUND_SCREENING_DECISION_TIME.plusSeconds(60),
      ZoneOffset.UTC);

    private ExchangeCommandHandler handlerAt(Clock clock) {
      return new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
        new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY,
        SOME_MARGIN, new ExchangeStateUpdater(), clock);
    }

    @Test
    void shouldSaveTheReturnsScreeningAndCarryOutTheReturnOrder() {
      // given
      var ordered = returnOrderedExchange();
      var changes = returnScreeningEntered(ordered);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestVenueReturnScreening(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.screening(new ResultWait(SOME_REFUND_SCREENING_REFERENCE,
        SOME_SCREENING_TIMEOUT)));
      then(exchanges).should().save(changes.getLast().exchange());
      changes.forEach(change -> then(eventPublisher).should(inOrder).publish(change.event()));
      assertThat(changes.getLast().exchange()).extracting(Exchange::awaitsReturnOrder, Exchange::venueReturn)
        .containsExactly(false, null);
    }

    @Test
    void shouldWriteNothingWhenTheReturnsScreeningWasAlreadyRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returnScreeningExchange()));

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestVenueReturnScreening(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.screening(new ResultWait(SOME_REFUND_SCREENING_REFERENCE,
        SOME_SCREENING_TIMEOUT)));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerTheReturnsWaitOnceTheScreenedReturnWasRequested() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedReturningExchange()));

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestVenueReturnScreening(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.refundRequested(new ResultWait(
        venueReturnReference(SOME_EXCHANGE_ID), SOME_PAYOUT_TIMEOUT)));
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldWaitForAnAddressWhenNoneIsOnFile(CapturedOutput output) {
      // given
      var ordered = ordered(orderFailedWithoutRefundAddressExchange(), SOME_RETURN_ORDER);
      var changes = returnScreeningEntered(ordered);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestVenueReturnScreening(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.none());
      assertThat(changes.getLast().exchange().getCurrentState())
        .isEqualTo(Exchange.Stage.VENUE_RETURN_ADDRESS_MISSING);
      assertThat(output.getAll()).containsPattern("ERROR .*No Refund Address for the return from the Venue");
    }

    @Test
    void shouldWriteNothingWhileTheReturnWaitsForAnAddress() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returnAddressMissingExchange()));

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestVenueReturnScreening(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.none());
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldScreenTheOperatorsAddressForTheStoppedReturnUnderTheNextNumber() {
      // given
      var given = returnScreeningStoppedExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
      var changes = returnScreeningEntered(given);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(given));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_CLOCK).requestVenueReturnScreening(SOME_EXCHANGE_ID);

      // then
      assertThat(actual).isEqualTo(RefundScreeningStart.screening(new ResultWait(SECOND_REFUND_SCREENING_REFERENCE,
        SOME_SCREENING_TIMEOUT)));
    }

    @Test
    void shouldSaveTheReturnAndPublishItsWithdrawalOnAProceed() {
      // given
      var screening = returnScreeningExchange();
      var changes = refundScreeningDecided(screening, ScreeningDecision.PROCEED);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(changes.getLast().exchange())).willReturn(changes.getLast().exchange());
      InOrder inOrder = Mockito.inOrder(eventPublisher);

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_DECISION_CLOCK).applyRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED, null);

      // then
      assertThat(actual).isEqualTo(RefundScreeningEnd.refundRequested(new ResultWait(
        venueReturnReference(SOME_EXCHANGE_ID), SOME_PAYOUT_TIMEOUT)));
      then(exchanges).should().save(changes.getLast().exchange());
      changes.forEach(change -> then(eventPublisher).should(inOrder).publish(change.event()));
    }

    @Test
    void shouldWriteNothingWhenTheReturnsProceedWasAlreadyApplied() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedReturningExchange()));

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_DECISION_CLOCK).applyRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED, null);

      // then
      assertThat(actual).isEqualTo(RefundScreeningEnd.refundRequested(new ResultWait(
        venueReturnReference(SOME_EXCHANGE_ID), SOME_PAYOUT_TIMEOUT)));
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldStopTheReturnForAnOperatorOnARefusal(CapturedOutput output) {
      // given
      var screening = returnScreeningExchange();
      var change = refundScreeningDecided(screening, ScreeningDecision.REFUSE).getLast();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screening));
      given(exchanges.save(change.exchange())).willReturn(change.exchange());

      // when
      var actual = handlerAt(SOME_REFUND_SCREENING_DECISION_CLOCK).applyRefundScreening(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.REFUSE, null);

      // then
      assertThat(actual).isEqualTo(RefundScreeningEnd.stopped());
      assertThat(change.exchange().venueReturn()).isNull();
      assertThat(output.getAll()).containsPattern("ERROR .*Refund Address screening stopped the refund, the Exchange "
        + "waits for an operator exchangeId=" + SOME_EXCHANGE_ID);
    }

    @Test
    void shouldRestartAScreenedReturnsRetryWithAScreening() {
      // given
      var orderedRetry = screenedReturnFailedExchange().orderRecovery(SOME_RETRY_ORDER, LATER).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(orderedRetry));
      given(exchanges.save(any(Exchange.class))).willAnswer(invocation -> invocation.getArgument(0));

      // when
      var actual = handlerAt(LATER).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.restarted());
    }

    @Test
    void shouldAnswerTheReturnsRestartAgainWithNoWriteOnceTheRetryIsScreened() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
        .willReturn(Optional.of(retriedAt(screenedReturnFailedExchange(), LATER)));

      // when
      var actual = handlerAt(LATER).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.restarted());
      then(eventPublisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerTheRetryOfATimedOutScreenedReturnAsRetriedUnderTheSameReference() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
        .willReturn(Optional.of(retriedAt(screenedReturnTimedOutExchange(), LATER)));

      // when
      var actual = handlerAt(LATER).carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_FAILED);

      // then
      assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(venueReturnReference(SOME_EXCHANGE_ID),
        SOME_PAYOUT_TIMEOUT), 0));
      then(eventPublisher).shouldHaveNoInteractions();
    }
  }

  static Stream<Exchange> screeningStages() {
    return Stream.of(refundScreeningExchange(), refundScreeningStoppedExchange());
  }

  @Nested
  class ConvertedReturnTests {

    @BeforeEach
    void setUp() {
      handler = new ExchangeCommandHandler(exchanges, eventPublisher, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
        REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, new PostingTimeout(SOME_POSTING_TIMEOUT),
        new ScreeningTimeout(SOME_SCREENING_TIMEOUT), new SweepTimeout(SOME_SWEEP_TIMEOUT),
        new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
        SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
        SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY, SOME_MARGIN, new ExchangeStateUpdater(),
        SOME_SWEEP_CLOCK);
    }

    private void found(Exchange exchange) {
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    }

    private void saves(Exchange exchange) {
      given(exchanges.save(exchange)).willReturn(exchange);
    }

    @Nested
    class WhenSellingBack {

      @Test
      void shouldRequestTheSellBack() {
        // given
        var ordered = sellBackOrderedExchange();
        found(ordered);
        saves(sellBackEntered(ordered).getLast().exchange());

        // when
        handler.requestSellBack(SOME_EXCHANGE_ID);

        // then
        then(eventPublisher).should().publish(new VenueOrderRequested(SOME_EXCHANGE_ID, SECOND_ORDER_REFERENCE,
          SOME_SELL_BACK_AMOUNT, Asset.BTC));
      }

      @Test
      void shouldAnswerTheSellBacksWait() {
        // given
        var ordered = sellBackOrderedExchange();
        found(ordered);
        saves(sellBackEntered(ordered).getLast().exchange());

        // when
        var actual = handler.requestSellBack(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).contains(new ResultWait(SECOND_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT));
      }

      @Test
      void shouldWriteNothingWhenTheSellBackIsRequestedAgain() {
        // given
        found(sellingBackExchange());

        // when
        handler.requestSellBack(SOME_EXCHANGE_ID);

        // then
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      void shouldAnswerTheSameWaitWhenTheSellBackIsRequestedAgain() {
        // given
        found(sellingBackExchange());

        // when
        var actual = handler.requestSellBack(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).contains(new ResultWait(SECOND_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT));
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldWaitForAnAddressWithNoneOnFile(CapturedOutput output) {
        // given
        var ordered = ordered(payoutRefusedWithoutRefundAddressExchange(), SOME_RETURN_ORDER);
        found(ordered);
        saves(sellBackEntered(ordered).getLast().exchange());

        // when
        var actual = handler.requestSellBack(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEmpty();
        assertThat(output.getAll()).containsPattern("ERROR .*No Refund Address for the return of a converted deposit");
      }

      @Test
      void shouldWriteNothingWhileStillWaitingForAnAddress() {
        // given
        found(convertedReturnAddressMissingExchange());

        // when
        handler.requestSellBack(SOME_EXCHANGE_ID);

        // then
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      void shouldApplyAFilledSellBackAndSayItPosts() {
        // given
        var selling = sellingBackExchange();
        found(selling);
        saves(sellBackSettled(selling, SHORT_SELL_BACK).getLast().exchange());

        // when
        var actual = handler.applySellBack(SOME_EXCHANGE_ID, SHORT_SELL_BACK);

        // then
        assertThat(actual).isEqualTo(ConversionStep.POST_THEN_END);
      }

      @Test
      void shouldAnswerTheSameStepForAResultAppliedAgain() {
        // given
        found(sellBackSettledExchange(SHORT_SELL_BACK));

        // when
        var actual = handler.applySellBack(SOME_EXCHANGE_ID, SHORT_SELL_BACK);

        // then
        assertThat(actual).isEqualTo(ConversionStep.POST_THEN_END);
      }

      @Test
      void shouldWriteNothingForAResultAppliedAgain() {
        // given
        found(sellBackSettledExchange(SHORT_SELL_BACK));

        // when
        handler.applySellBack(SOME_EXCHANGE_ID, SHORT_SELL_BACK);

        // then
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldStopASellBackThatSoldNothing(CapturedOutput output) {
        // given
        var selling = sellingBackExchange();
        found(selling);
        saves(sellBackSettled(selling, UNFILLED_SELL_BACK).getLast().exchange());

        // when
        var actual = handler.applySellBack(SOME_EXCHANGE_ID, UNFILLED_SELL_BACK);

        // then
        assertThat(actual.posts()).isFalse();
        assertThat(output.getAll()).containsPattern("ERROR .*Sell-back stopped, the Exchange waits for an operator");
      }

      @Test
      void shouldStopARejectedSellBack() {
        // given
        var selling = sellingBackExchange();
        found(selling);
        saves(sellBackSettled(selling, FAILED_ORDER).getLast().exchange());

        // when
        var actual = handler.applySellBack(SOME_EXCHANGE_ID, FAILED_ORDER);

        // then
        assertThat(actual).isEqualTo(ConversionStep.STOP);
      }

      @Test
      void shouldStopATimedOutSellBackOnce() {
        // given
        var selling = sellingBackExchange();
        found(selling);

        // when
        handler.sellBackTimedOut(SOME_EXCHANGE_ID);

        // then
        then(exchanges).should().save(selling.failSellBack(SOME_SWEEP_CLOCK).exchange());
      }

      @Test
      void shouldWriteNothingForASecondTimeout() {
        // given
        found(sellBackTimedOutExchange());

        // when
        handler.sellBackTimedOut(SOME_EXCHANGE_ID);

        // then
        then(exchanges).shouldHaveNoMoreInteractions();
      }
    }

    @Nested
    class WhenPostingTheSellBack {

      @Test
      void shouldRequestThePosting() {
        // given
        var settled = sellBackSettledExchange(SHORT_SELL_BACK);
        found(settled);

        // when
        handler.requestSellBackPosting(SOME_EXCHANGE_ID);

        // then
        then(exchanges).should().save(settled.requestSellBackPosting(SOME_SWEEP_CLOCK).exchange());
      }

      @Test
      void shouldAnswerThePostingsWait() {
        // given
        found(sellBackSettledExchange(SHORT_SELL_BACK));

        // when
        var actual = handler.requestSellBackPosting(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEqualTo(new ResultWait(SECOND_ORDER_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
      }

      @Test
      void shouldWriteNothingWhenThePostingIsRequestedAgain() {
        // given
        found(sellBackPostingExchange(SHORT_SELL_BACK));

        // when
        handler.requestSellBackPosting(SOME_EXCHANGE_ID);

        // then
        then(exchanges).shouldHaveNoMoreInteractions();
      }

      @Test
      void shouldAnswerTheSameWaitWhenThePostingIsRequestedAgain() {
        // given
        found(sellBackPostingExchange(SHORT_SELL_BACK));

        // when
        var actual = handler.requestSellBackPosting(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEqualTo(new ResultWait(SECOND_ORDER_POSTING_REFERENCE, SOME_POSTING_TIMEOUT));
      }

      @Test
      void shouldSayTheDepositIsSoldBackOncePosted() {
        // given
        var posting = sellBackPostingExchange(SHORT_SELL_BACK);
        found(posting);
        saves(sellBackPosted(posting, PostingOutcome.POSTED).getLast().exchange());

        // when
        var actual = handler.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE,
          PostingOutcome.POSTED);

        // then
        assertThat(actual).isEqualTo(SellBackPostingEnd.SOLD_BACK);
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldSayARemainderIsLeftOnceAPartFillIsPosted(CapturedOutput output) {
        // given
        var posting = sellBackPostingExchange(PART_FILLED_SELL_BACK);
        found(posting);
        saves(sellBackPosted(posting, PostingOutcome.POSTED).getLast().exchange());

        // when
        var actual = handler.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE,
          PostingOutcome.POSTED);

        // then
        assertThat(actual).isEqualTo(SellBackPostingEnd.REMAINDER_LEFT);
        assertThat(output.getAll()).containsPattern("ERROR .*Sell-back left a tradable remainder");
      }

      @Test
      void shouldSayARefusedPostingStopsTheReturn() {
        // given
        var posting = sellBackPostingExchange(SHORT_SELL_BACK);
        found(posting);
        saves(sellBackPosted(posting, PostingOutcome.REFUSED).getLast().exchange());

        // when
        var actual = handler.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE,
          PostingOutcome.REFUSED);

        // then
        assertThat(actual).isEqualTo(SellBackPostingEnd.REFUSED);
      }

      @Test
      void shouldAnswerTheSameEndForAPostingAppliedAgain() {
        // given
        found(sellBackPostedExchange(SHORT_SELL_BACK));

        // when
        var actual = handler.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE,
          PostingOutcome.POSTED);

        // then
        assertThat(actual).isEqualTo(SellBackPostingEnd.SOLD_BACK);
      }

      @Test
      void shouldWriteNothingForAPostingAppliedAgain() {
        // given
        found(sellBackPostedExchange(SHORT_SELL_BACK));

        // when
        handler.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE, PostingOutcome.POSTED);

        // then
        then(exchanges).shouldHaveNoMoreInteractions();
      }

      @Test
      void shouldStopATimedOutPostingOnce() {
        // given
        var posting = sellBackPostingExchange(SHORT_SELL_BACK);
        found(posting);

        // when
        handler.sellBackPostingTimedOut(SOME_EXCHANGE_ID);

        // then
        then(exchanges).should().save(posting.failSellBackPosting(SOME_SWEEP_CLOCK).exchange());
      }

      @Test
      void shouldWriteNothingForASecondPostingTimeout() {
        // given
        found(sellBackPostingFailedExchange());

        // when
        handler.sellBackPostingTimedOut(SOME_EXCHANGE_ID);

        // then
        then(exchanges).shouldHaveNoMoreInteractions();
      }
    }

    @Nested
    class WhenSettlingTheYield {

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldWriteOffAShortfallAndAlertAnOperator(CapturedOutput output) {
        // given
        var posted = sellBackPostedExchange(SHORT_SELL_BACK);
        var settled = soldBackSettled(posted).getLast();
        found(posted);
        saves(settled.exchange());

        // when
        handler.settleSellBack(SOME_EXCHANGE_ID);

        // then
        then(eventPublisher).should().publish(settled.event());
        assertThat(output.getAll()).containsPattern("ERROR .*Converted deposit returned for less than it was swept");
      }

      @Test
      void shouldWaitForTheShortfallsWriteOff() {
        // given
        var posted = sellBackPostedExchange(SHORT_SELL_BACK);
        found(posted);
        saves(soldBackSettled(posted).getLast().exchange());

        // when
        var actual = handler.settleSellBack(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEqualTo(SellBackSettlement.shortfall(shortfallOrigin(SOME_EXCHANGE_ID)));
      }

      @Test
      void shouldWaitForTheSameShortfallWhenSettledAgain() {
        // given
        found(shortfallPendingExchange());

        // when
        var actual = handler.settleSellBack(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEqualTo(SellBackSettlement.shortfall(shortfallOrigin(SOME_EXCHANGE_ID)));
      }

      @Test
      void shouldWriteNothingWhenSettledAgain() {
        // given
        found(shortfallPendingExchange());

        // when
        handler.settleSellBack(SOME_EXCHANGE_ID);

        // then
        then(exchanges).shouldHaveNoMoreInteractions();
        then(eventPublisher).shouldHaveNoInteractions();
      }

      @Test
      void shouldPostASurplusAndWaitForItsPosting() {
        // given
        var posted = sellBackPostedExchange(SURPLUS_SELL_BACK);
        found(posted);
        saves(soldBackSettled(posted).getLast().exchange());

        // when
        var actual = handler.settleSellBack(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEqualTo(SellBackSettlement.surplus(new ResultWait(surplusPostingReference(
          SOME_EXCHANGE_ID), SOME_POSTING_TIMEOUT)));
      }

      @Test
      void shouldSettleNothingWhenTheYieldMatchesTheSweep() {
        // given
        found(shortfallSettledExchange(true));

        // when
        var actual = handler.settleSellBack(SOME_EXCHANGE_ID);

        // then
        assertThat(actual).isEqualTo(SellBackSettlement.none());
      }

      @Test
      void shouldApplyAPostedShortfallOnce() {
        // given
        var pending = shortfallPendingExchange();
        found(pending);

        // when
        handler.applyShortfall(SOME_EXCHANGE_ID, shortfallOrigin(SOME_EXCHANGE_ID), true);

        // then
        then(exchanges).should().save(shortfallSettled(pending, true));
      }

      @Test
      void shouldWriteNothingForAShortfallAppliedAgain() {
        // given
        found(shortfallSettledExchange(true));

        // when
        handler.applyShortfall(SOME_EXCHANGE_ID, shortfallOrigin(SOME_EXCHANGE_ID), true);

        // then
        then(exchanges).shouldHaveNoMoreInteractions();
      }

      @Test
      @ExtendWith(OutputCaptureExtension.class)
      void shouldStopOnARejectedShortfall(CapturedOutput output) {
        // given
        var pending = shortfallPendingExchange();
        found(pending);

        // when
        handler.applyShortfall(SOME_EXCHANGE_ID, shortfallOrigin(SOME_EXCHANGE_ID), false);

        // then
        then(exchanges).should().save(shortfallSettled(pending, false));
        assertThat(output.getAll()).containsPattern("ERROR .*Shortfall write-off rejected");
      }

      @Test
      void shouldApplyAPostedSurplusOnce() {
        // given
        var posting = surplusPostingExchange();
        found(posting);

        // when
        handler.applySurplusPosting(SOME_EXCHANGE_ID, surplusPostingReference(SOME_EXCHANGE_ID), PostingOutcome.POSTED);

        // then
        then(exchanges).should().save(new ExchangeStateUpdater().apply(posting, posting.surplusPostingSteps(
          surplusPostingReference(SOME_EXCHANGE_ID), PostingOutcome.POSTED, SOME_SWEEP_CLOCK)).getLast().exchange());
      }

      @Test
      void shouldWriteNothingForASurplusPostingAppliedAgain() {
        // given
        found(surplusPostedExchange());

        // when
        handler.applySurplusPosting(SOME_EXCHANGE_ID, surplusPostingReference(SOME_EXCHANGE_ID), PostingOutcome.POSTED);

        // then
        then(exchanges).shouldHaveNoMoreInteractions();
      }

      @Test
      void shouldStopATimedOutSurplusPostingOnce() {
        // given
        var posting = surplusPostingExchange();
        found(posting);

        // when
        handler.surplusPostingTimedOut(SOME_EXCHANGE_ID);

        // then
        then(exchanges).should().save(posting.failSurplusPosting(SOME_SWEEP_CLOCK).exchange());
      }
    }

    @Nested
    class WhenRetrying {

      @Test
      void shouldRetryATimedOutSellBackUnderItsReference() {
        // given
        var ordered = ordered(sellBackTimedOutExchange(), retryOrder("retry-converted-return"));
        found(ordered);
        saves(retrySteps(ordered).getLast().exchange());

        // when
        var actual = handler.carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_SELL_BACK_FAILED);

        // then
        assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SECOND_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT),
          0));
      }

      @Test
      void shouldRetryARefusedSellBackPostingUnderItsSecondReference() {
        // given
        var refused = sellBackPosted(sellBackPostingExchange(SHORT_SELL_BACK), PostingOutcome.REFUSED).getLast()
          .exchange();
        var ordered = ordered(refused, retryOrder("retry-converted-return"));
        found(ordered);
        saves(retrySteps(ordered).getLast().exchange());

        // when
        var actual = handler.carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED);

        // then
        assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(SECOND_ORDER_POSTING_REFERENCE + ":2",
          SOME_POSTING_TIMEOUT), 0));
      }

      @Test
      void shouldWaitForARejectedShortfallUnderItsNextOriginWithNoTimeout() {
        // given
        var ordered = ordered(shortfallSettledExchange(false), retryOrder("retry-converted-return"));
        found(ordered);
        saves(retrySteps(ordered).getLast().exchange());

        // when
        var actual = handler.carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED);

        // then
        assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(shortfallOrigin(SOME_EXCHANGE_ID) + ":2",
          Duration.ZERO), 0));
      }

      @Test
      void shouldRecordARejectedShortfallAgainUnderItsNextOrigin() {
        // given
        var ordered = ordered(shortfallSettledExchange(false), retryOrder("retry-converted-return"));
        found(ordered);
        saves(retrySteps(ordered).getLast().exchange());

        // when
        handler.carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED);

        // then
        then(eventPublisher).should().publish(new WriteOffDue(SOME_EXCHANGE_ID, new RecordWriteOff(
          shortfallOrigin(SOME_EXCHANGE_ID) + ":2", SOME_EXCHANGE_ID, null, SOME_SHORTFALL,
          LedgerAccount.OWED_TO_GUESTS,
          SHORTFALL_REASON)));
      }

      @Test
      void shouldPostATimedOutSurplusAgainUnderItsReference() {
        // given
        var ordered = ordered(surplusPostingFailedExchange(), retryOrder("retry-converted-return"));
        found(ordered);
        saves(retrySteps(ordered).getLast().exchange());

        // when
        var actual = handler.carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED);

        // then
        assertThat(actual).isEqualTo(Recovery.retried(new ResultWait(surplusPostingReference(SOME_EXCHANGE_ID),
          SOME_POSTING_TIMEOUT), 0));
      }
    }
  }
}
