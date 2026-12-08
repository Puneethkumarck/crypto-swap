package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMovingExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.tokenRefundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HoldingMoveRequesterTest {

  private static final HoldingMoveStart MOVE_REQUESTED = HoldingMoveStart.requested(
    new ResultWait(SOME_HOLDING_MOVE_REFERENCE, SOME_REFUND_TIMEOUT));

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private RefundFeeProvider refundFees;
  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private HoldingMoveRequester requester;

  @Test
  void shouldRequestTheMoveLessTheFeeEstimateOfTheDepositsAsset() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_REFUND_FEE_ESTIMATE);
    given(commandHandler.requestHoldingMove(SOME_EXCHANGE_ID, SOME_REFUND_FEE_ESTIMATE)).willReturn(MOVE_REQUESTED);

    // when
    var actual = requester.requestMove(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(MOVE_REQUESTED);
  }

  @Test
  void shouldRequestATokenMoveWithoutReadingAFee() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(tokenRefundAddressMissingExchange("100")));
    given(commandHandler.requestHoldingMove(SOME_EXCHANGE_ID, null)).willReturn(MOVE_REQUESTED);

    // when
    var actual = requester.requestMove(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(MOVE_REQUESTED);
    then(refundFees).shouldHaveNoInteractions();
  }

  @Test
  void shouldAnswerTheAddressOnFileWithoutReadingTheFee() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressGivenExchange()));

    // when
    var actual = requester.requestMove(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(HoldingMoveStart.addressOnFile());
    then(refundFees).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldReadNothingOnceTheMoveIsDecided() {
    // given
    var moving = holdingMovingExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(moving));
    given(commandHandler.holdingMoveStart(moving)).willReturn(MOVE_REQUESTED);

    // when
    var actual = requester.requestMove(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(MOVE_REQUESTED);
    then(refundFees).shouldHaveNoInteractions();
  }

  @Test
  void shouldChangeNothingWhenCustodyServiceCannotGiveTheFee() {
    // given
    var unavailable = DependencyUnavailableException.of("custody-service", 503, new IllegalStateException("down"));
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressMissingExchange()));
    given(refundFees.refundFeeOf(Asset.BTC)).willThrow(unavailable);

    // when / then
    assertThatThrownBy(() -> requester.requestMove(SOME_EXCHANGE_ID)).isSameAs(unavailable);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldSayWhenNoExchangeHasTheId() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> requester.requestMove(SOME_EXCHANGE_ID)).isInstanceOf(ExchangeNotFoundException.class);
    then(refundFees).shouldHaveNoInteractions();
  }
}
