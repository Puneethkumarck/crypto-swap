package com.cryptoswap.exchange.domain.notice;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_ANSWER_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_NOTICE_LINKS;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_ACTION_LINK_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_KEY;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_MESSAGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.orderedReissue;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.sentReissue;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;

import com.cryptoswap.exchange.domain.exceptions.ActionLinkNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.EmailUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exchange.ActionTokenGenerator;
import com.cryptoswap.exchange.domain.exchange.ActionTokenRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenPurpose;
import com.cryptoswap.exchange.domain.exchange.model.core.IssuedActionToken;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkOrder;
import com.cryptoswap.exchange.domain.notice.model.core.EmailReceipt;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// An operator emails a Guest a new action link (#43): checks before any write, the order before the token, the token
// before the email, the outcome after it.
@ExtendWith(MockitoExtension.class)
class ActionLinkReissueServiceTest {

  private final NoticeComposer composer = new NoticeComposer(SOME_NOTICE_LINKS);

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private ActionLinkReissueRepository reissues;
  @Mock
  private ActionLinkReissueCommandHandler commandHandler;
  @Mock
  private ActionTokenGenerator tokenGenerator;
  @Mock
  private ActionTokenRepository tokens;
  @Mock
  private EmailSender sender;

  private ActionLinkReissueService service;

  @BeforeEach
  void createService() {
    service = new ActionLinkReissueService(exchanges, reissues, commandHandler, tokenGenerator, tokens, composer,
      sender, SOME_ACTION_CLOCK);
  }

  @Test
  void shouldOrderMakeATokenSendAndSettle() {
    // given
    var pending = refundAddressMissingExchange();
    var ordered = orderedReissue(pending.id());
    var sent = sentReissue(pending.id());
    var email = composer.composeReissue(pending, SOME_REISSUE_EMAIL, SOME_ACTION_TOKEN);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(reissues.find(pending.id(), SOME_REISSUE_KEY)).willReturn(Optional.empty());
    given(commandHandler.order(pending.id(), SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER))
      .willReturn(ordered);
    given(tokenGenerator.next()).willReturn(SOME_ACTION_TOKEN);
    given(sender.send(email)).willReturn(new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID));
    given(commandHandler.settle(ordered, new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID))).willReturn(sent);

    // when
    var actual = service.reissue(SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(sent);
  }

  @Test
  void shouldSaveTheTokensHashBeforeTheEmailIsSent() {
    // given
    var pending = refundAddressMissingExchange();
    var ordered = orderedReissue(pending.id());
    var email = composer.composeReissue(pending, SOME_REISSUE_EMAIL, SOME_ACTION_TOKEN);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(reissues.find(pending.id(), SOME_REISSUE_KEY)).willReturn(Optional.empty());
    given(commandHandler.order(pending.id(), SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER))
      .willReturn(ordered);
    given(tokenGenerator.next()).willReturn(SOME_ACTION_TOKEN);
    given(sender.send(email)).willReturn(new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID));
    given(commandHandler.settle(ordered, new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID)))
      .willReturn(sentReissue(pending.id()));

    // when
    service.reissue(SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER);

    // then
    var inOrder = inOrder(tokens, sender);
    inOrder.verify(tokens).save(new IssuedActionToken(pending.id(), SOME_ACTION_TOKEN.hash(),
      ActionTokenPurpose.OPERATOR_REISSUE, SOME_ACTION_CLOCK.instant()));
    inOrder.verify(sender).send(email);
  }

  @Test
  void shouldSendTheApprovalTextWhileTheApprovalIsOpen() {
    // given
    var awaiting = awaitingApprovalExchange();
    var ordered = orderedReissue(awaiting.id());
    var email = composer.composeReissue(awaiting, SOME_REISSUE_EMAIL, SOME_ACTION_TOKEN);
    var service = new ActionLinkReissueService(exchanges, reissues, commandHandler, tokenGenerator, tokens, composer,
      sender, SOME_ANSWER_CLOCK);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaiting));
    given(reissues.find(awaiting.id(), SOME_REISSUE_KEY)).willReturn(Optional.empty());
    given(commandHandler.order(awaiting.id(), SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER))
      .willReturn(ordered);
    given(tokenGenerator.next()).willReturn(SOME_ACTION_TOKEN);
    given(sender.send(email)).willReturn(new EmailReceipt.Undeliverable());
    given(commandHandler.settle(ordered, new EmailReceipt.Undeliverable())).willReturn(ordered);

    // when
    service.reissue(SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER);

    // then
    then(sender).should().send(email);
  }

  @Test
  void shouldAnswerASettledOrderAndSendNothing() {
    // given
    var pending = refundAddressMissingExchange();
    var sent = sentReissue(pending.id());
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(reissues.find(pending.id(), SOME_REISSUE_KEY)).willReturn(Optional.of(sent));

    // when
    var actual = service.reissue(SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(sent);
    then(commandHandler).shouldHaveNoInteractions();
    then(tokens).shouldHaveNoInteractions();
    then(sender).shouldHaveNoInteractions();
  }

  @Test
  void shouldSendAgainWithANewTokenAndNoSecondOrderWhenTheOrderIsUnsettled() {
    // given
    var pending = refundAddressMissingExchange();
    var ordered = orderedReissue(pending.id());
    var email = composer.composeReissue(pending, SOME_REISSUE_EMAIL, SOME_ACTION_TOKEN);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(reissues.find(pending.id(), SOME_REISSUE_KEY)).willReturn(Optional.of(ordered));
    given(tokenGenerator.next()).willReturn(SOME_ACTION_TOKEN);
    given(sender.send(email)).willReturn(new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID));
    given(commandHandler.settle(ordered, new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID)))
      .willReturn(sentReissue(pending.id()));

    // when
    service.reissue(SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER);

    // then
    then(commandHandler).should().settle(ordered, new EmailReceipt.Sent(SOME_REISSUE_MESSAGE_ID));
    then(commandHandler).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldLeaveTheOrderUnsettledWhenTheVendorIsUnavailable() {
    // given
    var pending = refundAddressMissingExchange();
    var ordered = orderedReissue(pending.id());
    var email = composer.composeReissue(pending, SOME_REISSUE_EMAIL, SOME_ACTION_TOKEN);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(reissues.find(pending.id(), SOME_REISSUE_KEY)).willReturn(Optional.empty());
    given(commandHandler.order(pending.id(), SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER))
      .willReturn(ordered);
    given(tokenGenerator.next()).willReturn(SOME_ACTION_TOKEN);
    given(sender.send(email)).willThrow(EmailUnavailableException.of("Postmark", 503));

    // when / then
    assertThatThrownBy(() -> service.reissue(SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER))
      .isInstanceOf(EmailUnavailableException.class)
      .hasMessage("Postmark is unavailable, status 503");
    then(commandHandler).should().order(pending.id(), SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER);
    then(commandHandler).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldRefuseAKeyUsedForAnotherAddress() {
    // given
    var pending = refundAddressMissingExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(reissues.find(pending.id(), SOME_REISSUE_KEY)).willReturn(Optional.of(sentReissue(pending.id())));
    var other = new ActionLinkOrder(SOME_REISSUE_KEY, "other@example.com", SOME_ACTION_LINK_ORDER.reason());

    // when / then
    assertThatThrownBy(() -> service.reissue(SOME_EXCHANGE_ID, other, ALICE_USER))
      .isInstanceOf(IdempotencyException.class)
      .hasMessage("The Idempotency-Key ops-link-1 was already used to send a link elsewhere or for another reason");
    then(commandHandler).shouldHaveNoInteractions();
    then(sender).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnExchangeThatWaitsForNoAnswer() {
    // given
    var created = createdExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
    given(reissues.find(created.id(), SOME_REISSUE_KEY)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> service.reissue(SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER))
      .isInstanceOf(ActionLinkNotWantedException.class)
      .hasMessage("Exchange %s waits for no answer from the Guest".formatted(SOME_EXCHANGE_ID));
    then(commandHandler).shouldHaveNoInteractions();
    then(tokens).shouldHaveNoInteractions();
    then(sender).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnUnknownExchange() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> service.reissue(SOME_EXCHANGE_ID, SOME_ACTION_LINK_ORDER, ALICE_USER))
      .isInstanceOf(ExchangeNotFoundException.class)
      .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
  }
}
