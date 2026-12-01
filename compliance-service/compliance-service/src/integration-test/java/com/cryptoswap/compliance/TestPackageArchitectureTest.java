package com.cryptoswap.compliance;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.library.GeneralCodingRules;
import org.junit.jupiter.api.Test;

class TestPackageArchitectureTest {

  private static final String BASE = "com.cryptoswap.compliance";
  private static final JavaClasses PRODUCTION_AND_TESTS = new ClassFileImporter().importPackages(BASE);

  @Test
  void shouldKeepTestsInThePackageOfTheClassTheyTest() {
    GeneralCodingRules.testClassesShouldResideInTheSamePackageAsImplementation().check(PRODUCTION_AND_TESTS);
  }
}
