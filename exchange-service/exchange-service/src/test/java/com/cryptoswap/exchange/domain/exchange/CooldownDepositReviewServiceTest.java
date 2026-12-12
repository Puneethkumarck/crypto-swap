package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.SOME_COOLDOWN_REVIEW_REASON;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownReview;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownScreeningReference;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.heldCooldownComplianceRecord;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.heldCooldownExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withPostedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreenedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.CooldownReviewNotOpenException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.ReportNotDueException;
import com.cryptoswap.exchange.domain.exceptions.ReportTimeInFutureException;
import com.cryptoswap.exchange.domain.exceptions.RescreenNotOfferedException;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ScreeningResult;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CooldownDepositReviewServiceTest {

  private static final String KEY = "8a4f3b5c-6d7e-4f8a-9b0c-1d2e3f4a5b6c";

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private ComplianceRecordProvider complianceRecords;
  @Mock
  private ComplianceReviewRecorder complianceReviews;
  @Mock
  private ExchangeOperatorCommandHandler commandHandler;

  private CooldownDepositReviewService service;

  @BeforeEach
  void createService() {
    service = new CooldownDepositReviewService(exchanges, complianceRecords, complianceReviews, commandHandler,
      SOME_ACTION_CLOCK);
  }

  private static CooldownReviewAction action(Exchange exchange, CooldownReviewAction.Kind kind, boolean rescreened) {
    return cooldownReview(kind, KEY, cooldownScreeningReference(exchange), rescreened, SOME_ACTION_CLOCK);
  }

  @Test
  void shouldRecordARefundInComplianceServiceBeforeApplyingIt() {
    // given
    var held = heldCooldownExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
    given(complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .willReturn(heldCooldownComplianceRecord(held, ScreeningResult.FLAGGED, SOME_ACTION_CLOCK));
    var expected = action(held, CooldownReviewAction.Kind.REFUND, false);
    given(commandHandler.reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, expected, ALICE_USER))
      .willReturn(held);

    // when
    var actual = service.decide(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY, CooldownReviewAction.Kind.REFUND,
      SOME_COOLDOWN_REVIEW_REASON, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(held);
    InOrder inOrder = Mockito.inOrder(complianceReviews, commandHandler);
    then(complianceReviews).should(inOrder).recordCooldownDepositDecision(SOME_EXCHANGE_ID, KEY,
      CooldownReviewAction.Kind.REFUND, cooldownScreeningReference(held), ALICE_USER);
    then(commandHandler).should(inOrder).reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, expected,
      ALICE_USER);
  }

  @Test
  void shouldScreenAgainOnARefundOfAHoldTheVendorCouldNotAnswer() {
    // given
    var held = heldCooldownExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
    given(complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .willReturn(heldCooldownComplianceRecord(held, ScreeningResult.UNAVAILABLE, SOME_ACTION_CLOCK));

    // when
    service.decide(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY, CooldownReviewAction.Kind.REFUND,
      SOME_COOLDOWN_REVIEW_REASON, ALICE_USER);

    // then
    then(commandHandler).should().reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
      action(held, CooldownReviewAction.Kind.REFUND, true), ALICE_USER);
  }

  @Test
  void shouldKeepWithoutReadingTheRecord() {
    // given
    var held = heldCooldownExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

    // when
    service.decide(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY, CooldownReviewAction.Kind.KEEP,
      SOME_COOLDOWN_REVIEW_REASON, ALICE_USER);

    // then
    then(complianceRecords).shouldHaveNoInteractions();
    then(complianceReviews).should().recordCooldownDepositDecision(SOME_EXCHANGE_ID, KEY,
      CooldownReviewAction.Kind.KEEP, cooldownScreeningReference(held), ALICE_USER);
    then(commandHandler).should().reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
      action(held, CooldownReviewAction.Kind.KEEP, false), ALICE_USER);
  }

  @Test
  void shouldAnswerAReplayWithoutCallingAnyone() {
    // given
    var held = heldCooldownExchange();
    var kept = new ExchangeStateUpdater().apply(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
      action(held, CooldownReviewAction.Kind.KEEP, false), SOME_ACTION_CLOCK)).getLast().exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(kept));

    // when
    var actual = service.decide(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY, CooldownReviewAction.Kind.KEEP,
      SOME_COOLDOWN_REVIEW_REASON, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(kept);
    then(complianceReviews).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAKeyAnotherDepositsOrderUsedBeforeCallingComplianceService() {
    // given
    var withOther = withPostedExtraDeposit(heldCooldownExchange(), new SeenDeposit("other-transfer", "0xother",
      cryptoAmount("1.25", Asset.ETH), 12));
    var otherId = withOther.requireExtraDeposit("other-transfer").publicId();
    var ordered = withOther.orderExtraDeposit(otherId, new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE, KEY, null,
      "Closed", "ops-alice", null, SOME_ACTION_CLOCK.instant(), false), SOME_DEPOSIT_CLOCK).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));

    // when / then
    assertThatThrownBy(() -> service.decide(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY,
      CooldownReviewAction.Kind.KEEP, SOME_COOLDOWN_REVIEW_REASON, ALICE_USER))
      .isInstanceOf(IdempotencyException.class);
    then(complianceRecords).shouldHaveNoInteractions();
    then(complianceReviews).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseADecisionOnADepositNotHeldBeforeCallingComplianceService() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withScreenedCooldownDeposit(finishedCoolingExchange())));

    // when / then
    assertThatThrownBy(() -> service.decide(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY,
      CooldownReviewAction.Kind.REFUND, SOME_COOLDOWN_REVIEW_REASON, ALICE_USER))
      .isInstanceOf(CooldownReviewNotOpenException.class);
    then(complianceRecords).shouldHaveNoInteractions();
    then(complianceReviews).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldAnswerNotFoundForATransferWithNoCooldownDeposit() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldCooldownExchange()));

    // when / then
    assertThatThrownBy(() -> service.decide(SOME_EXCHANGE_ID, "another-transfer", KEY,
      CooldownReviewAction.Kind.KEEP, SOME_COOLDOWN_REVIEW_REASON, ALICE_USER))
      .isInstanceOf(ExtraDepositNotFoundException.class);
  }

  @Test
  void shouldApplyNothingWhenComplianceServiceIsUnavailable() {
    // given
    var held = heldCooldownExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
    willThrow(DependencyUnavailableException.unusableAnswer("compliance-service", "down", null))
      .given(complianceReviews).recordCooldownDepositDecision(SOME_EXCHANGE_ID, KEY, CooldownReviewAction.Kind.KEEP,
        cooldownScreeningReference(held), ALICE_USER);

    // when / then
    assertThatThrownBy(() -> service.decide(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY,
      CooldownReviewAction.Kind.KEEP, SOME_COOLDOWN_REVIEW_REASON, ALICE_USER))
      .isInstanceOf(DependencyUnavailableException.class);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldScreenAgainOnARescreenOfAHoldTheVendorCouldNotAnswer() {
    // given
    var held = heldCooldownExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
    given(complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .willReturn(heldCooldownComplianceRecord(held, ScreeningResult.UNAVAILABLE, SOME_ACTION_CLOCK));

    // when
    service.rescreen(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY, SOME_COOLDOWN_REVIEW_REASON, ALICE_USER);

    // then
    then(commandHandler).should().reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
      action(held, CooldownReviewAction.Kind.RESCREEN, true), ALICE_USER);
    then(complianceReviews).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseARescreenOfAHoldTheVendorAnswered() {
    // given
    var held = heldCooldownExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
    given(complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .willReturn(heldCooldownComplianceRecord(held, ScreeningResult.FLAGGED, SOME_ACTION_CLOCK));

    // when / then
    assertThatThrownBy(() -> service.rescreen(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY, SOME_COOLDOWN_REVIEW_REASON,
      ALICE_USER)).isInstanceOf(RescreenNotOfferedException.class);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldAnswerUnavailableWhenTheRecordLacksTheHeldScreening() {
    // given
    var held = heldCooldownExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
    given(complianceRecords.complianceRecordOf(SOME_EXCHANGE_ID))
      .willReturn(new ComplianceRecord(SOME_EXCHANGE_ID, List.of(), List.of(), List.of(), List.of()));

    // when / then
    assertThatThrownBy(() -> service.rescreen(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY, SOME_COOLDOWN_REVIEW_REASON,
      ALICE_USER)).isInstanceOf(DependencyUnavailableException.class);
  }

  @Test
  void shouldRecordTheReportOfAKeptDeposit() {
    // given
    var held = heldCooldownExchange();
    var kept = new ExchangeStateUpdater().apply(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
      action(held, CooldownReviewAction.Kind.KEEP, false), SOME_ACTION_CLOCK)).getLast().exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(kept));
    var madeAt = SOME_ACTION_CLOCK.instant().minus(Duration.ofHours(1)).truncatedTo(ChronoUnit.MICROS);
    var reportKey = "0c6b5d7e-8f9a-4b0c-9d2e-3f4a5b6c7d8e";

    // when
    service.recordReport(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reportKey, madeAt, "SAR filed", ALICE_USER);

    // then
    then(commandHandler).should().reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
      new CooldownReviewAction(CooldownReviewAction.Kind.REPORT, reportKey, "SAR filed", ALICE_USER.name(), null,
        false, madeAt, SOME_ACTION_CLOCK.instant().truncatedTo(ChronoUnit.MICROS)),
      ALICE_USER);
    then(complianceReviews).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAReportMadeAfterTheServicesClock() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldCooldownExchange()));

    // when / then
    assertThatThrownBy(() -> service.recordReport(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY,
      SOME_ACTION_CLOCK.instant().plusSeconds(1), "SAR filed", ALICE_USER))
      .isInstanceOf(ReportTimeInFutureException.class);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAReportOfADepositNeverKept() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldCooldownExchange()));

    // when / then
    assertThatThrownBy(() -> service.recordReport(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, KEY,
      SOME_ACTION_CLOCK.instant(), "SAR filed", ALICE_USER)).isInstanceOf(ReportNotDueException.class);
    then(commandHandler).shouldHaveNoInteractions();
  }
}
