package com.cryptoswap.venue;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

// All Venue access goes through the Venue port: no domain or application class may call out over
// HTTP or reach the Venue's adapter. Only infrastructure.client holds HTTP clients.
class VenueAccessArchitectureTest {

  private static final String BASE = "com.cryptoswap.venue";
  private static final JavaClasses PROD = new ClassFileImporter()
    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
    .importPackages(BASE);

  @Test
  void shouldKeepHttpClientsOutOfDomainAndApplication() {
    noClasses().that().resideInAnyPackage(BASE + ".domain..", BASE + ".application..")
      .should().dependOnClassesThat().resideInAnyPackage(
        "java.net.http..", "org.springframework.web.client..", "org.springframework.http.client..",
        "org.springframework.web.service..", "org.springframework.cloud.openfeign..", "feign..",
        BASE + ".infrastructure.client..")
      .check(PROD);
  }
}
