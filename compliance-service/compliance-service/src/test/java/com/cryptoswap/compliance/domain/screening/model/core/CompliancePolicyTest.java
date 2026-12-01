package com.cryptoswap.compliance.domain.screening.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CompliancePolicyTest {

  @Test
  void shouldProceedOnClearAndRefuseOtherwiseByDefault() {
    // given
    var expected = Map.of(
      ScreeningResult.CLEAR, Decision.PROCEED,
      ScreeningResult.FLAGGED, Decision.REFUSE,
      ScreeningResult.UNAVAILABLE, Decision.REFUSE);

    // when
    var actual = decisionsOf(CompliancePolicy.DEFAULT);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldApplyAConfiguredDecisionForEachResult() {
    // given
    var policy = new CompliancePolicy(Decision.HOLD, Decision.HOLD, Decision.PROCEED);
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
    assertThatThrownBy(() -> new CompliancePolicy(Decision.PROCEED, null, Decision.REFUSE))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("onFlagged");
  }

  private static Map<ScreeningResult, Decision> decisionsOf(CompliancePolicy policy) {
    var decisions = new EnumMap<ScreeningResult, Decision>(ScreeningResult.class);
    for (var result : ScreeningResult.values()) {
      decisions.put(result, policy.decide(result));
    }
    return decisions;
  }
}
