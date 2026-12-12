package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_REFUSAL;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_RELEASE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingClaimedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.HeldRefundAddressNotOpenException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressRefusedException;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences.RefundAddressSource;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HeldRefundAddressServiceTest {

  private static final String RELEASE_REFERENCE = ScreeningReferences.refundAddress(SOME_EXCHANGE_ID,
    RefundAddressSource.RELEASE, SOME_HELD_ADDRESS_KEY, SOME_REFUND_ADDRESS);

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private AddressScreening addressScreening;
  @Mock
  private ExchangeOperatorCommandHandler commandHandler;

  private HeldRefundAddressService service;

  @BeforeEach
  void createService() {
    service = new HeldRefundAddressService(exchanges, addressScreening, commandHandler);
  }

  @Test
  void shouldReleaseAHeldAddressScreeningClears() {
    // given
    var claimed = holdingClaimedExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingHeldExchange()));
    given(addressScreening.screen(RELEASE_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, SOME_REFUND_ADDRESS))
      .willReturn(ScreeningDecision.PROCEED);
    given(commandHandler.decideHeldRefundAddress(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE, ALICE_USER))
      .willReturn(claimed);

    // when
    var actual = service.decide(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(claimed);
  }

  @ParameterizedTest
  @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
  void shouldRefuseAReleaseScreeningDoesNotClearAndRecordNothing(ScreeningDecision decision) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingHeldExchange()));
    given(addressScreening.screen(RELEASE_REFERENCE, SOME_EXCHANGE_ID, Asset.BTC, SOME_REFUND_ADDRESS))
      .willReturn(decision);

    // when
    var thrown = catchThrowable(() -> service.decide(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE, ALICE_USER));

    // then
    assertThat(thrown).isInstanceOf(RefundAddressRefusedException.class);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAHeldAddressWithoutScreeningIt() {
    // given
    var refused = holdingHeldExchange().decideHeldRefundAddress(SOME_HELD_ADDRESS_REFUSAL).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingHeldExchange()));
    given(commandHandler.decideHeldRefundAddress(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_REFUSAL, ALICE_USER))
      .willReturn(refused);

    // when
    var actual = service.decide(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_REFUSAL, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(refused);
    then(addressScreening).shouldHaveNoInteractions();
  }

  @Test
  void shouldAnswerAReplayWithTheExchangeAsItIsWithoutScreening() {
    // given
    var claimed = holdingClaimedExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(claimed));

    // when
    var actual = service.decide(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(claimed);
    then(addressScreening).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseADecisionOnAnotherAddressThanTheOneHeldWithoutScreening() {
    // given
    var other = new HeldRefundAddressOrder("held-other", HeldRefundAddressOutcome.RELEASE, "bc1qanotheraddress",
      "Ownership checked");
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingHeldExchange()));

    // when
    var thrown = catchThrowable(() -> service.decide(SOME_EXCHANGE_ID, other, ALICE_USER));

    // then
    assertThat(thrown).isInstanceOf(HeldRefundAddressNotOpenException.class);
    then(addressScreening).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }
}
