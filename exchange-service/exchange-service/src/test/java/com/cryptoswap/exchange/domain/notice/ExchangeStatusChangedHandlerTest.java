package com.cryptoswap.exchange.domain.notice;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_ANSWER_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_ANSWER_TIME;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_DEADLINE_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.unapprovedRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchangeWithoutEmail;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withConfirmingExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_NOTICE_LINKS;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;

import com.cryptoswap.exchange.domain.exceptions.EmailRefusedException;
import com.cryptoswap.exchange.domain.exceptions.EmailUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.ActionTokenGenerator;
import com.cryptoswap.exchange.domain.exchange.ActionTokenRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenPurpose;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IssuedActionToken;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;
import com.cryptoswap.exchange.domain.notice.model.core.Notice;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeKind;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeOutcome;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeStatusChangedHandlerTest {

  private static final String SOME_MESSAGE_ID = "b7bc2f4a-e38e-4336-af7d-e6c392c2f817";

  private final NoticeComposer composer = new NoticeComposer(SOME_NOTICE_LINKS);

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private NoticeRepository notices;
  @Mock
  private ActionTokenGenerator tokenGenerator;
  @Mock
  private ActionTokenRepository tokens;
  @Mock
  private EmailSender sender;

  @Test
  void shouldSendTheApprovalNoticeWithATokenWhoseHashIsSavedFirst() {
    // given
    var exchange = awaitingApprovalExchange();
    var email = composer.compose(exchange, NoticeKind.APPROVAL_NEEDED, SOME_ACTION_TOKEN);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.APPROVAL_NEEDED)).willReturn(Optional.empty());
    given(tokenGenerator.next()).willReturn(SOME_ACTION_TOKEN);
    given(sender.send(email)).willReturn(new EmailReceipt.Sent(SOME_MESSAGE_ID));

    // when
    handler().handle(changedTo(Exchange.Status.AWAITING_APPROVAL));

    // then
    var order = inOrder(tokens, sender, notices);
    then(tokens).should(order).save(new IssuedActionToken(exchange.id(), SOME_ACTION_TOKEN.hash(),
      ActionTokenPurpose.APPROVAL_NEEDED_NOTICE, SOME_ANSWER_TIME));
    then(sender).should(order).send(email);
    then(notices).should(order).record(new Notice(exchange.id(), NoticeKind.APPROVAL_NEEDED, NoticeOutcome.SENT,
      SOME_MESSAGE_ID, SOME_ANSWER_TIME));
  }

  @Test
  void shouldSendTheRefundAddressNoticeWithAToken() {
    // given
    var exchange = refundAddressMissingExchange();
    var email = composer.compose(exchange, NoticeKind.REFUND_ADDRESS_NEEDED, SOME_ACTION_TOKEN);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.REFUND_ADDRESS_NEEDED)).willReturn(Optional.empty());
    given(tokenGenerator.next()).willReturn(SOME_ACTION_TOKEN);
    given(sender.send(email)).willReturn(new EmailReceipt.Sent(SOME_MESSAGE_ID));

    // when
    handler().handle(changedTo(Exchange.Status.REFUND_PENDING));

    // then
    var order = inOrder(tokens, sender, notices);
    then(tokens).should(order).save(new IssuedActionToken(exchange.id(), SOME_ACTION_TOKEN.hash(),
      ActionTokenPurpose.REFUND_ADDRESS_NEEDED_NOTICE, SOME_ANSWER_TIME));
    then(sender).should(order).send(email);
    then(notices).should(order).record(new Notice(exchange.id(), NoticeKind.REFUND_ADDRESS_NEEDED, NoticeOutcome.SENT,
      SOME_MESSAGE_ID, SOME_ANSWER_TIME));
  }

  @Test
  void shouldSendTheFinishedNoticeWithNoToken() {
    // given
    var exchange = paidOutExchange();
    var email = composer.compose(exchange, NoticeKind.FINISHED, null);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.FINISHED)).willReturn(Optional.empty());
    given(sender.send(email)).willReturn(new EmailReceipt.Sent(SOME_MESSAGE_ID));

    // when
    handler().handle(changedTo(Exchange.Status.FINISHED));

    // then
    then(notices).should().record(new Notice(exchange.id(), NoticeKind.FINISHED, NoticeOutcome.SENT, SOME_MESSAGE_ID,
      SOME_ANSWER_TIME));
    then(tokenGenerator).shouldHaveNoInteractions();
    then(tokens).shouldHaveNoInteractions();
  }

  @Test
  void shouldStillAskForTheApprovalOfAnExchangeHeldInVerifyingByAnExtraDeposit() {
    // given
    var exchange = withConfirmingExtraDeposit(awaitingApprovalExchange());
    var email = composer.compose(exchange, NoticeKind.APPROVAL_NEEDED, SOME_ACTION_TOKEN);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.APPROVAL_NEEDED)).willReturn(Optional.empty());
    given(tokenGenerator.next()).willReturn(SOME_ACTION_TOKEN);
    given(sender.send(email)).willReturn(new EmailReceipt.Sent(SOME_MESSAGE_ID));

    // when
    handler().handle(changedTo(Exchange.Status.VERIFYING));

    // then
    then(notices).should().record(new Notice(exchange.id(), NoticeKind.APPROVAL_NEEDED, NoticeOutcome.SENT,
      SOME_MESSAGE_ID, SOME_ANSWER_TIME));
  }

  @Test
  void shouldStillSendTheFinishedNoticeOfAnExchangeHeldInVerifyingByAnExtraDeposit() {
    // given
    var exchange = withConfirmingExtraDeposit(paidOutExchange());
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.FINISHED)).willReturn(Optional.empty());
    given(sender.send(composer.compose(exchange, NoticeKind.FINISHED, null)))
      .willReturn(new EmailReceipt.Sent(SOME_MESSAGE_ID));

    // when
    handler().handle(changedTo(Exchange.Status.VERIFYING));

    // then
    then(notices).should().record(new Notice(exchange.id(), NoticeKind.FINISHED, NoticeOutcome.SENT, SOME_MESSAGE_ID,
      SOME_ANSWER_TIME));
  }

  @Test
  void shouldSendNothingMoreWhenTheOverlayClosesOnANoticeAlreadySent() {
    // given
    var exchange = paidOutExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.FINISHED)).willReturn(Optional.of(new Notice(exchange.id(),
      NoticeKind.FINISHED, NoticeOutcome.SENT, SOME_MESSAGE_ID, SOME_ANSWER_TIME)));

    // when
    handler().handle(changedTo(Exchange.Status.FINISHED));

    // then
    then(sender).shouldHaveNoInteractions();
  }

  @Test
  void shouldRecordANoticeTheVendorWillNotDeliverToTheRecipient() {
    // given
    var exchange = paidOutExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.FINISHED)).willReturn(Optional.empty());
    given(sender.send(composer.compose(exchange, NoticeKind.FINISHED, null)))
      .willReturn(new EmailReceipt.Undeliverable());

    // when
    handler().handle(changedTo(Exchange.Status.FINISHED));

    // then
    then(notices).should().record(new Notice(exchange.id(), NoticeKind.FINISHED, NoticeOutcome.UNDELIVERABLE, null,
      SOME_ANSWER_TIME));
  }

  @Test
  void shouldEndQuietlyWhenAnotherDeliveryRecordedTheNoticeFirst() {
    // given
    var exchange = paidOutExchange();
    var notice = new Notice(exchange.id(), NoticeKind.FINISHED, NoticeOutcome.SENT, SOME_MESSAGE_ID, SOME_ANSWER_TIME);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.FINISHED)).willReturn(Optional.empty());
    given(sender.send(composer.compose(exchange, NoticeKind.FINISHED, null)))
      .willReturn(new EmailReceipt.Sent(SOME_MESSAGE_ID));
    given(notices.record(notice)).willReturn(false);

    // when
    handler().handle(changedTo(Exchange.Status.FINISHED));

    // then
    then(notices).should().record(notice);
  }

  @Test
  void shouldSendNothingForANoticeAlreadyRecorded() {
    // given
    var exchange = awaitingApprovalExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.APPROVAL_NEEDED)).willReturn(Optional.of(new Notice(exchange.id(),
      NoticeKind.APPROVAL_NEEDED, NoticeOutcome.SENT, SOME_MESSAGE_ID, SOME_ANSWER_TIME)));

    // when
    handler().handle(changedTo(Exchange.Status.AWAITING_APPROVAL));

    // then
    then(tokenGenerator).shouldHaveNoInteractions();
    then(tokens).shouldHaveNoInteractions();
    then(sender).shouldHaveNoInteractions();
    then(notices).shouldHaveNoMoreInteractions();
  }

  @ParameterizedTest
  @EnumSource(value = Exchange.Status.class, names = {"AWAITING_APPROVAL", "REFUND_PENDING", "FINISHED"})
  void shouldSendNothingToAnExchangeWithNoEmail(Exchange.Status status) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchangeWithoutEmail()));

    // when
    handler().handle(changedTo(status));

    // then
    then(tokens).shouldHaveNoInteractions();
    then(sender).shouldHaveNoInteractions();
    then(notices).shouldHaveNoInteractions();
  }

  @ParameterizedTest
  @EnumSource(value = Exchange.Status.class, names = {"AWAITING_APPROVAL", "REFUND_PENDING",
    "FINISHED"}, mode = EnumSource.Mode.EXCLUDE)
  void shouldSendNothingForAnyOtherStatus(Exchange.Status status) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));

    // when
    handler().handle(changedTo(status));

    // then
    then(tokens).shouldHaveNoInteractions();
    then(sender).shouldHaveNoInteractions();
    then(notices).shouldHaveNoInteractions();
  }

  @Test
  void shouldSendNothingForRefundPendingWithARefundInFlight() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(unapprovedRefundingExchange()));

    // when
    handler().handle(changedTo(Exchange.Status.REFUND_PENDING));

    // then
    then(tokens).shouldHaveNoInteractions();
    then(sender).shouldHaveNoInteractions();
    then(notices).shouldHaveNoInteractions();
  }

  @Test
  void shouldSendNothingForAnApprovalPastItsDeadline() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaitingApprovalExchange()));

    // when
    handler(SOME_DEADLINE_CLOCK).handle(changedTo(Exchange.Status.AWAITING_APPROVAL));

    // then
    then(tokens).shouldHaveNoInteractions();
    then(sender).shouldHaveNoInteractions();
    then(notices).shouldHaveNoInteractions();
  }

  @Test
  void shouldSendNothingForAFinishedChangeOfAnExchangeNotFinished() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));

    // when
    handler().handle(changedTo(Exchange.Status.FINISHED));

    // then
    then(sender).shouldHaveNoInteractions();
    then(notices).shouldHaveNoInteractions();
  }

  @Test
  void shouldKeepTheTokenAndRecordNoNoticeWhenTheVendorIsUnavailable() {
    // given
    var exchange = awaitingApprovalExchange();
    var email = composer.compose(exchange, NoticeKind.APPROVAL_NEEDED, SOME_ACTION_TOKEN);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.APPROVAL_NEEDED)).willReturn(Optional.empty());
    given(tokenGenerator.next()).willReturn(SOME_ACTION_TOKEN);
    given(sender.send(email)).willThrow(EmailUnavailableException.of("Postmark", 503));
    var handler = handler();

    // when / then
    assertThatThrownBy(() -> handler.handle(changedTo(Exchange.Status.AWAITING_APPROVAL)))
      .isInstanceOf(EmailUnavailableException.class)
      .hasMessage("Postmark is unavailable, status 503");
    then(tokens).should().save(new IssuedActionToken(exchange.id(), SOME_ACTION_TOKEN.hash(),
      ActionTokenPurpose.APPROVAL_NEEDED_NOTICE, SOME_ANSWER_TIME));
    then(notices).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldRecordNoNoticeWhenTheVendorRefusesOurConfiguration() {
    // given
    var exchange = paidOutExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));
    given(notices.find(exchange.id(), NoticeKind.FINISHED)).willReturn(Optional.empty());
    given(sender.send(composer.compose(exchange, NoticeKind.FINISHED, null)))
      .willThrow(EmailRefusedException.of("Postmark", 401, 10));
    var handler = handler();

    // when / then
    assertThatThrownBy(() -> handler.handle(changedTo(Exchange.Status.FINISHED)))
      .isInstanceOf(EmailRefusedException.class)
      .hasMessage("Postmark refused a send with status 401 and error code 10");
    then(notices).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldRefuseAStatusChangeOfAnUnknownExchange() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    var handler = handler();

    // when / then
    assertThatThrownBy(() -> handler.handle(changedTo(Exchange.Status.FINISHED)))
      .isInstanceOf(ExchangeNotFoundException.class)
      .hasMessage("No Exchange has the Exchange ID " + SOME_EXCHANGE_ID);
    then(sender).shouldHaveNoInteractions();
  }

  private ExchangeStatusChangedHandler handler() {
    return handler(SOME_ANSWER_CLOCK);
  }

  private ExchangeStatusChangedHandler handler(Clock clock) {
    return new ExchangeStatusChangedHandler(exchanges, notices, tokenGenerator, tokens, composer, sender, clock);
  }

  private static ExchangeStatusChanged changedTo(Exchange.Status status) {
    return new ExchangeStatusChanged(SOME_EXCHANGE_ID, status, SOME_ANSWER_TIME);
  }
}
