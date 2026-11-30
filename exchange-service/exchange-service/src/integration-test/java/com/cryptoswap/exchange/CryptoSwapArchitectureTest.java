package com.cryptoswap.exchange;

import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import com.cryptoswap.platform.archrules.CryptoSwapArchitectureRules;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/** Applies every crypto-swap rule shared through {@code platform/architecture-rules} (ADR-0011, ADR-0013). */
class CryptoSwapArchitectureTest {

  private static final String BASE = "com.cryptoswap.exchange";
  private static final JavaClasses PROD = new ClassFileImporter()
    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
    .importPackages(BASE);

  @TestFactory
  Stream<DynamicTest> shouldFollowEveryCryptoSwapRule() {
    return CryptoSwapArchitectureRules.all(BASE).stream()
      .map(rule -> dynamicTest(rule.getDescription(), () -> rule.check(PROD)));
  }
}
