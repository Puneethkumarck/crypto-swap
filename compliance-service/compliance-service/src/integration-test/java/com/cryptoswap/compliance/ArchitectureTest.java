package com.cryptoswap.compliance;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackages;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

class ArchitectureTest {

  private static final String BASE = "com.cryptoswap.compliance";
  private static final JavaClasses PROD = new ClassFileImporter()
    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
    .importPackages(BASE);

  @Test
  void layersRespectDependencyDirection() {
    layeredArchitecture()
      .consideringOnlyDependenciesInLayers()
      .withOptionalLayers(true)
      .layer("CONTRACTS").definedBy(BASE + ".api.model..")
      .layer("CONFIG").definedBy(BASE + ".application.config..")
      .layer("APPLICATION").definedBy(
        BASE + ".application.controller..", BASE + ".application.stream..",
        BASE + ".application.job..", BASE + ".application.security..")
      .layer("DOMAIN").definedBy(BASE + ".domain..")
      .layer("INFRASTRUCTURE").definedBy(BASE + ".infrastructure..")
      .whereLayer("CONTRACTS").mayNotAccessAnyLayer()
      .whereLayer("DOMAIN").mayNotAccessAnyLayer()
      .whereLayer("APPLICATION").mayOnlyAccessLayers("CONTRACTS", "CONFIG", "DOMAIN")
      .whereLayer("INFRASTRUCTURE").mayOnlyAccessLayers("CONTRACTS", "CONFIG", "DOMAIN")
      .check(PROD);
  }

  @Test
  void domainIsFrameworkFree() {
    noClasses().that().resideInAPackage(BASE + ".domain..")
      .should().dependOnClassesThat().resideInAnyPackage(
        "jakarta.persistence..", "org.springframework.web..",
        "org.springframework.cloud..", "org.springframework.messaging..",
        "org.springframework.kafka..", "org.springframework.data..", "io.awspring..",
        "io.namastack..", "feign..", "com.fasterxml.jackson..", "tools.jackson..")
      .check(PROD);
  }

  @Test
  void entitiesStayInPersistenceAdapters() {
    classes().that().areAnnotatedWith(jakarta.persistence.Entity.class)
      .should().resideInAPackage(BASE + ".infrastructure.db..").allowEmptyShould(true)
      .check(PROD);
  }

  @Test
  void controllersStayInApplication() {
    classes().that().areAnnotatedWith(org.springframework.web.bind.annotation.RestController.class)
      .should().resideInAPackage(BASE + ".application.controller..").allowEmptyShould(true)
      .check(PROD);
  }

  @Test
  void adaptersImplementDomainPorts() {
    classes().that().resideInAPackage(BASE + ".infrastructure..")
      .and().haveSimpleNameEndingWith("Adapter")
      .should().implement(com.tngtech.archunit.base.DescribedPredicate.describe(
        "a domain port", c -> c.getPackageName().startsWith(BASE + ".domain")))
      .allowEmptyShould(true)
      .check(PROD);
  }

  @Test
  void domainUsesSpringOnlyForWiringAndTransactions() {
    noClasses().that().resideInAPackage(BASE + ".domain..")
      .should().dependOnClassesThat(resideInAPackage("org.springframework..")
        .and(resideOutsideOfPackages("org.springframework.stereotype..", "org.springframework.transaction..")))
      .check(PROD);
  }

  @Test
  void generalCodingRules() {
    NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS.check(PROD);
    NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING.check(PROD);
    NO_CLASSES_SHOULD_USE_FIELD_INJECTION.check(PROD);
    NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS.check(PROD);
  }
}
