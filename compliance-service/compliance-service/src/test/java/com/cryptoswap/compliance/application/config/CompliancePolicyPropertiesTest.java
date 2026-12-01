package com.cryptoswap.compliance.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningPolicy;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class CompliancePolicyPropertiesTest {

  private static final String PREFIX = "application.compliance-policy";

  @Test
  void shouldApplyTheDefaultsOfEachKindWithoutConfiguration() {
    // when
    var actual = policyFrom(Map.of());

    // then
    assertThat(actual).isEqualTo(CompliancePolicy.DEFAULT);
  }

  @Test
  void shouldHoldAFlaggedRecipientAddressWhenConfiguredTo() {
    // given
    var expected = new CompliancePolicy(new ScreeningPolicy(Decision.PROCEED, Decision.HOLD, Decision.REFUSE),
      CompliancePolicy.DEPOSIT_DEFAULT);

    // when
    var actual = policyFrom(Map.of(PREFIX + ".recipient-address.on-flagged", "HOLD"));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseAFlaggedDepositWhenConfiguredToWithoutChangingTheRecipientAddressRules() {
    // given
    var expected = new CompliancePolicy(CompliancePolicy.RECIPIENT_ADDRESS_DEFAULT,
      new ScreeningPolicy(Decision.PROCEED, Decision.REFUSE, Decision.HOLD));

    // when
    var actual = policyFrom(Map.of(PREFIX + ".deposit.on-flagged", "REFUSE"));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  private static CompliancePolicy policyFrom(Map<String, String> properties) {
    return new Binder(new MapConfigurationPropertySource(properties))
      .bindOrCreate(PREFIX, CompliancePolicyProperties.class)
      .toPolicy();
  }
}
