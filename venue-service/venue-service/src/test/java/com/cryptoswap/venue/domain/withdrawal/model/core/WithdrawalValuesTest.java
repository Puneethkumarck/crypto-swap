package com.cryptoswap.venue.domain.withdrawal.model.core;

import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.aRequestWithdrawal;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WithdrawalValuesTest {

  @ParameterizedTest
  @CsvSource({"0", "-1"})
  void shouldRefuseAClaimThatIsNotPositive(long seconds) {
    // given
    var duration = Duration.ofSeconds(seconds);

    // when / then
    assertThatThrownBy(() -> new WithdrawalClaim(duration))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A withdrawal claim must be positive, not " + duration);
  }

  @ParameterizedTest
  @CsvSource({"0,1", "1,0"})
  void shouldRefuseLimitsThatAreNotPositive(int maxFailedChecks, int withdrawalsPerPoll) {
    // when / then
    assertThatThrownBy(() -> new WithdrawalLimits(maxFailedChecks, withdrawalsPerPoll))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Limits must be positive, got maxFailedChecks=%d withdrawalsPerPoll=%d"
        .formatted(maxFailedChecks, withdrawalsPerPoll));
  }

  @Test
  void shouldRefuseARequestToWithdrawNothing() {
    // given
    var request = aRequestWithdrawal().amount(new CryptoAmount(BigDecimal.ZERO, Asset.ETH));

    // when / then
    assertThatThrownBy(request::build)
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A withdrawal sends a positive amount, got 0");
  }

  @Test
  void shouldRefuseANegativeFeeReportedByTheVenue() {
    // given
    var fee = new BigDecimal("-0.001");

    // when / then
    assertThatThrownBy(() -> new VenueWithdrawalStatus.Completed("0xabc", fee))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A withdrawal fee is not negative, got -0.001");
  }
}
