package com.cryptoswap.compliance.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class CompliancePolicyPropertiesTest {

  private static final String PREFIX = "application.compliance-policy";

  @Test
  void shouldProceedOnClearAndRefuseOtherwiseWithoutConfiguration() {
    // when
    var actual = policyFrom(Map.of());

    // then
    assertThat(actual).isEqualTo(CompliancePolicy.DEFAULT);
  }

  @Test
  void shouldHoldAFlaggedResultWhenConfiguredTo() {
    // when
    var actual = policyFrom(Map.of(PREFIX + ".on-flagged", "HOLD"));

    // then
    assertThat(actual).isEqualTo(new CompliancePolicy(Decision.PROCEED, Decision.HOLD, Decision.REFUSE));
  }

  private static CompliancePolicy policyFrom(Map<String, String> properties) {
    return new Binder(new MapConfigurationPropertySource(properties))
      .bindOrCreate(PREFIX, CompliancePolicyProperties.class)
      .toPolicy();
  }
}
