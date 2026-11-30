package com.cryptoswap.platform.archrules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.sample.api.model.ViolatingBoxedDoubleParameter;
import com.cryptoswap.sample.application.controller.FloatingPointOutsideCoveredPackages;
import com.cryptoswap.sample.application.controller.SystemClockOutsideDomainAndJobs;
import com.cryptoswap.sample.application.job.ViolatingSystemClockJob;
import com.cryptoswap.sample.domain.common.model.Asset;
import com.cryptoswap.sample.domain.common.model.CryptoAmount;
import com.cryptoswap.sample.domain.common.model.Money;
import com.cryptoswap.sample.domain.exchange.CompliantInjectedClock;
import com.cryptoswap.sample.domain.exchange.ViolatingCalendar;
import com.cryptoswap.sample.domain.exchange.ViolatingCurrentTimeMillis;
import com.cryptoswap.sample.domain.exchange.ViolatingInstantNow;
import com.cryptoswap.sample.domain.exchange.ViolatingNewDate;
import com.cryptoswap.sample.domain.exchange.ViolatingNowReference;
import com.cryptoswap.sample.domain.exchange.ViolatingZonedNow;
import com.cryptoswap.sample.domain.quote.CompliantCryptoOnly;
import com.cryptoswap.sample.domain.quote.CompliantDecimalOnly;
import com.cryptoswap.sample.domain.quote.CompliantFiatOnly;
import com.cryptoswap.sample.domain.quote.ViolatingBoxedFloatField;
import com.cryptoswap.sample.domain.quote.ViolatingBoxedFloatReturn;
import com.cryptoswap.sample.domain.quote.ViolatingCryptoAmountWithCurrencyCode;
import com.cryptoswap.sample.domain.quote.ViolatingDoubleInGenericAndArray;
import com.cryptoswap.sample.domain.quote.ViolatingPrimitiveDoubleField;
import com.cryptoswap.sample.domain.quote.ViolatingPrimitiveFloatParameter;
import com.cryptoswap.sample.infrastructure.db.ViolatingAssetWithMoney;
import com.cryptoswap.sample.infrastructure.db.ViolatingPrimitiveDoubleReturn;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CryptoSwapArchitectureRulesTest {

  private static final String BASE = "com.cryptoswap.sample";

  @Test
  void shouldExposeEveryRuleThroughAll() {
    // when
    var descriptions = CryptoSwapArchitectureRules.all(BASE).stream().map(ArchRule::getDescription).toList();

    // then
    assertThat(descriptions).hasSize(3).containsExactly(
      CryptoSwapArchitectureRules.timeComesFromAnInjectedClock(BASE).getDescription(),
      CryptoSwapArchitectureRules.noBinaryFloatingPoint(BASE).getDescription(),
      CryptoSwapArchitectureRules.cryptoAndFiatAmountsStayApart(BASE).getDescription());
  }

  @Test
  void shouldAcceptServiceWithNoClasses() {
    // given
    var noClasses = new ClassFileImporter().importPackages("com.cryptoswap.sample.none");

    // when/then
    assertThatCode(() -> CryptoSwapArchitectureRules.all(BASE).forEach(rule -> rule.check(noClasses)))
      .doesNotThrowAnyException();
  }

  @Nested
  class TimeComesFromAnInjectedClock {

    private final ArchRule rule = CryptoSwapArchitectureRules.timeComesFromAnInjectedClock(BASE);

    @ParameterizedTest
    @ValueSource(classes = {ViolatingInstantNow.class, ViolatingZonedNow.class, ViolatingNowReference.class,
      ViolatingCurrentTimeMillis.class, ViolatingNewDate.class, ViolatingCalendar.class,
      ViolatingSystemClockJob.class})
    void shouldRejectClassThatReadsTheSystemClock(Class<?> violating) {
      // given
      var classes = classes(violating);

      // when/then
      assertThatThrownBy(() -> rule.check(classes))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining(violating.getName());
    }

    @Test
    void shouldAcceptClassThatReadsTimeFromAGivenClock() {
      // given
      var classes = classes(CompliantInjectedClock.class);

      // when/then
      assertThatCode(() -> rule.check(classes)).doesNotThrowAnyException();
    }

    @Test
    void shouldIgnoreClassesOutsideDomainAndJobs() {
      // given
      var classes = classes(SystemClockOutsideDomainAndJobs.class);

      // when/then
      assertThatCode(() -> rule.check(classes)).doesNotThrowAnyException();
    }
  }

  @Nested
  class NoBinaryFloatingPoint {

    private final ArchRule rule = CryptoSwapArchitectureRules.noBinaryFloatingPoint(BASE);

    @ParameterizedTest
    @ValueSource(classes = {ViolatingPrimitiveDoubleField.class, ViolatingBoxedFloatField.class,
      ViolatingPrimitiveFloatParameter.class, ViolatingBoxedDoubleParameter.class,
      ViolatingPrimitiveDoubleReturn.class, ViolatingBoxedFloatReturn.class,
      ViolatingDoubleInGenericAndArray.class})
    void shouldRejectClassThatDeclaresAFloatingPointMember(Class<?> violating) {
      // given
      var classes = classes(violating);

      // when/then
      assertThatThrownBy(() -> rule.check(classes))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining(violating.getName());
    }

    @Test
    void shouldNameTheMemberAndItsType() {
      // given
      var classes = classes(ViolatingPrimitiveFloatParameter.class);

      // when/then
      assertThatThrownBy(() -> rule.check(classes))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining("A parameter of <" + ViolatingPrimitiveFloatParameter.class.getName()
          + ".scale(java.math.BigDecimal, float)> uses float; use BigDecimal");
    }

    @Test
    void shouldAcceptClassThatUsesDecimalsOnly() {
      // given
      var classes = classes(CompliantDecimalOnly.class);

      // when/then
      assertThatCode(() -> rule.check(classes)).doesNotThrowAnyException();
    }

    @Test
    void shouldIgnoreClassesOutsideDomainContractsAndPersistence() {
      // given
      var classes = classes(FloatingPointOutsideCoveredPackages.class);

      // when/then
      assertThatCode(() -> rule.check(classes)).doesNotThrowAnyException();
    }
  }

  @Nested
  class CryptoAndFiatAmountsStayApart {

    private final ArchRule rule = CryptoSwapArchitectureRules.cryptoAndFiatAmountsStayApart(BASE);

    @Test
    void shouldRejectCryptoAmountBesideCurrencyCode() {
      // given
      var classes = classes(ViolatingCryptoAmountWithCurrencyCode.class);

      // when/then
      assertThatThrownBy(() -> rule.check(classes))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining("Class <" + ViolatingCryptoAmountWithCurrencyCode.class.getName()
          + "> uses crypto CryptoAmount beside fiat CurrencyCode");
    }

    @Test
    void shouldRejectAssetBesideMoney() {
      // given
      var classes = classes(ViolatingAssetWithMoney.class);

      // when/then
      assertThatThrownBy(() -> rule.check(classes))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining("Class <" + ViolatingAssetWithMoney.class.getName()
          + "> uses crypto Asset beside fiat Money");
    }

    @ParameterizedTest
    @ValueSource(classes = {CompliantFiatOnly.class, CompliantCryptoOnly.class, CryptoAmount.class, Asset.class,
      Money.class})
    void shouldAcceptClassThatUsesOneKindOfAmount(Class<?> compliant) {
      // given
      var classes = classes(compliant);

      // when/then
      assertThatCode(() -> rule.check(classes)).doesNotThrowAnyException();
    }
  }

  private static JavaClasses classes(Class<?>... classes) {
    return new ClassFileImporter().importClasses(classes);
  }
}
