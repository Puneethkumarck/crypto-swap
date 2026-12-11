package com.cryptoswap.exchange.domain.notice;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.expiredCoolingExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchangeWithoutEmail;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withWaitingCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_NOTICE_LINKS;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.declinedExchangeAwaitingRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewRefusedExchangeAwaitingRefundAddress;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.notice.model.core.Email;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeKind;
import org.junit.jupiter.api.Test;

class NoticeComposerTest {

  private final NoticeComposer composer = new NoticeComposer(SOME_NOTICE_LINKS);

  @Test
  void shouldAskForAnAnswerToTheNewEstimateWithTheTokenInTheLink() {
    // when
    var actual = composer.compose(awaitingApprovalExchange(), NoticeKind.APPROVAL_NEEDED, SOME_ACTION_TOKEN);

    // then
    assertThat(actual).isEqualTo(new Email(SOME_EMAIL, "Your Exchange needs your answer", """
      Hello,

      The rate for your Exchange 5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90 has moved since you created it, so we need your \
      answer before we go on.

      Amount received: 0.5 BTC
      New estimate: 9.7 ETH
      Answer before: 2026-12-03 11:26 UTC

      Approve or decline the new estimate here:
      https://crypto-swap.test/exchanges/5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90\
      #secret=tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA

      If you do not answer in time, your deposit is refunded.

      Keep this link private: anyone who has it can act on your Exchange. It works for a limited time; after that, \
      use the private link you saved when you created the Exchange.

      We use this email address only for notices about this Exchange.
      """));
  }

  @Test
  void shouldAskForARefundAddressSayingWhyTheDepositIsRefunded() {
    // when
    var actual = composer.compose(refundAddressMissingExchange(), NoticeKind.REFUND_ADDRESS_NEEDED,
      SOME_ACTION_TOKEN);

    // then
    assertThat(actual).isEqualTo(new Email(SOME_EMAIL, "Your Exchange needs a Refund Address", """
      Hello,

      Your Exchange 5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90 cannot go ahead. The amount you sent is outside this pair's \
      limits, so it cannot be exchanged and will be refunded.

      We need an address to send it to. Give a Refund Address for BTC here:
      https://crypto-swap.test/exchanges/5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90\
      #secret=tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA

      Network fees are deducted from the refund.

      Keep this link private: anyone who has it can act on your Exchange. It works for a limited time; after that, \
      use the private link you saved when you created the Exchange.

      We use this email address only for notices about this Exchange.
      """));
  }

  @Test
  void shouldAskForARefundAddressForALaterDeposit() {
    // given
    var waiting = withWaitingCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());

    // when
    var actual = composer.compose(waiting, NoticeKind.REFUND_ADDRESS_NEEDED, SOME_ACTION_TOKEN);

    // then
    assertThat(actual).isEqualTo(new Email(SOME_EMAIL, "Your Exchange needs a Refund Address", """
      Hello,

      We received a later deposit to the deposit address of your Exchange 5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90 \
      after it ended. It cannot be exchanged and will be refunded.

      We need an address to send it to. Give a Refund Address for BTC here:
      https://crypto-swap.test/exchanges/5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90\
      #secret=tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA

      Network fees are deducted from the refund.

      Keep this link private: anyone who has it can act on your Exchange. It works for a limited time; after that, \
      use the private link you saved when you created the Exchange.

      We use this email address only for notices about this Exchange.
      """));
  }

  @Test
  void shouldSayTheGuestDeclinedWhenADeclinedRefundNeedsAnAddress() {
    // when
    var actual = composer.compose(declinedExchangeAwaitingRefundAddress(), NoticeKind.REFUND_ADDRESS_NEEDED,
      SOME_ACTION_TOKEN);

    // then
    assertThat(actual.text()).startsWith("""
      Hello,

      Your Exchange 5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90 cannot go ahead. You declined the new estimate, so your \
      deposit will be refunded.
      """);
  }

  @Test
  void shouldSayAReviewRefusedTheDepositWhenItsRefundNeedsAnAddress() {
    // when
    var actual = composer.compose(reviewRefusedExchangeAwaitingRefundAddress(), NoticeKind.REFUND_ADDRESS_NEEDED,
      SOME_ACTION_TOKEN);

    // then
    assertThat(actual.text()).startsWith("""
      Hello,

      Your Exchange 5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90 cannot go ahead. After a review, your deposit cannot be \
      exchanged and will be refunded.
      """);
  }

  @Test
  void shouldTellTheAmountReceivedAndTheHashWhenFinished() {
    // when
    var actual = composer.compose(paidOutExchange(), NoticeKind.FINISHED, null);

    // then
    assertThat(actual).isEqualTo(new Email(SOME_EMAIL, "Your Exchange is finished", """
      Hello,

      Your Exchange 5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90 is finished.

      You received: 8.07430021 ETH
      Transaction: 0x9fc76417374aa880d4449a1f7f31ec597f00b1f6f3dd2d66f4c9c6c445836d8b

      See your Exchange here:
      https://crypto-swap.test/exchanges/5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90

      We use this email address only for notices about this Exchange.
      """));
  }

  @Test
  void shouldRefuseAnExchangeWithNoEmail() {
    // given
    var withoutEmail = createdExchangeWithoutEmail();

    // when / then
    assertThatThrownBy(() -> composer.compose(withoutEmail, NoticeKind.FINISHED, null))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Exchange 5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90 has no email");
  }

  @Test
  void shouldSendAReissuedLinkToAnswerToTheAddressTheOperatorEntered() {
    // when
    var actual = composer.composeReissue(awaitingApprovalExchange(), "other@example.com", SOME_ACTION_TOKEN);

    // then
    assertThat(actual).isEqualTo(new Email("other@example.com", "A new link to answer for your Exchange", """
      Hello,

      Support sent you this link at your request. If you did not ask for it, you can ignore this email.

      The rate for your Exchange 5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90 has moved since you created it, so we need your \
      answer before we go on.

      Amount received: 0.5 BTC
      New estimate: 9.7 ETH
      Answer before: 2026-12-03 11:26 UTC

      Approve or decline the new estimate here:
      https://crypto-swap.test/exchanges/5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90\
      #secret=tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA

      If you do not answer in time, your deposit is refunded.

      Keep this link private: anyone who has it can act on your Exchange. It works for a limited time; after that, \
      use the private link you saved when you created the Exchange.

      We used this email address only to send you this link.
      """));
  }

  @Test
  void shouldSendAReissuedLinkToGiveARefundAddress() {
    // when
    var actual = composer.composeReissue(refundAddressMissingExchange(), "other@example.com", SOME_ACTION_TOKEN);

    // then
    assertThat(actual).isEqualTo(new Email("other@example.com", "A new link to give a Refund Address", """
      Hello,

      Support sent you this link at your request. If you did not ask for it, you can ignore this email.

      Your Exchange 5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90 cannot go ahead. The amount you sent is outside this pair's \
      limits, so it cannot be exchanged and will be refunded.

      We need an address to send it to. Give a Refund Address for BTC here:
      https://crypto-swap.test/exchanges/5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90\
      #secret=tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA

      Network fees are deducted from the refund.

      Keep this link private: anyone who has it can act on your Exchange. It works for a limited time; after that, \
      use the private link you saved when you created the Exchange.

      We used this email address only to send you this link.
      """));
  }

  @Test
  void shouldRefuseToReissueALinkForAnExchangeThatWaitsForNoAnswer() {
    // when / then
    assertThatThrownBy(() -> composer.composeReissue(paidOutExchange(), "other@example.com", SOME_ACTION_TOKEN))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Exchange 5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90 waits for no answer");
  }
}
