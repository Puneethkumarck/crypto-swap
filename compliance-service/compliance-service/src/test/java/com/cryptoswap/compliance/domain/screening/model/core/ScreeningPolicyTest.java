package com.cryptoswap.compliance.domain.screening.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ScreeningPolicyTest {

  @Test
  void shouldProceedOnClearAndRefuseOtherwiseForARecipientAddressByDefault() {
    // given
    var expected = Map.of(
      ScreeningResult.CLEAR, Decision.PROCEED,
      ScreeningResult.FLAGGED, Decision.REFUSE,
      ScreeningResult.UNAVAILABLE, Decision.REFUSE);

    // when
    var actual = decisionsOf(CompliancePolicy.DEFAULT.recipientAddress());

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldProceedOnClearAndHoldOtherwiseForADepositByDefault() {
    // given
    var expected = Map.of(
      ScreeningResult.CLEAR, Decision.PROCEED,
      ScreeningResult.FLAGGED, Decision.HOLD,
      ScreeningResult.UNAVAILABLE, Decision.HOLD);

    // when
    var actual = decisionsOf(CompliancePolicy.DEFAULT.deposit());

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldApplyAConfiguredDecisionForEachResult() {
    // given
    var policy = new ScreeningPolicy(Decision.HOLD, Decision.HOLD, Decision.PROCEED);
    var expected = Map.of(
      ScreeningResult.CLEAR, Decision.HOLD,
      ScreeningResult.FLAGGED, Decision.HOLD,
      ScreeningResult.UNAVAILABLE, Decision.PROCEED);

    // when
    var actual = decisionsOf(policy);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseAPolicyWithAMissingDecision() {
    // when / then
    assertThatThrownBy(() -> new ScreeningPolicy(Decision.PROCEED, null, Decision.REFUSE))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("onFlagged");
  }

  @Test
  void shouldRefuseACompliancePolicyWithoutDepositRules() {
    // when / then
    assertThatThrownBy(() -> new CompliancePolicy(CompliancePolicy.RECIPIENT_ADDRESS_DEFAULT, null))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("deposit");
  }

  @Test
  void shouldRefuseACompliancePolicyWithoutRecipientAddressRules() {
    // when / then
    assertThatThrownBy(() -> new CompliancePolicy(null, CompliancePolicy.DEPOSIT_DEFAULT))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("recipientAddress");
  }

  private static Map<ScreeningResult, Decision> decisionsOf(ScreeningPolicy policy) {
    var decisions = new EnumMap<ScreeningResult, Decision>(ScreeningResult.class);
    for (var result : ScreeningResult.values()) {
      decisions.put(result, policy.decide(result));
    }
    return decisions;
  }
}
