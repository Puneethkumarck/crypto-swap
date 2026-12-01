package com.cryptoswap.custody;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

// Custody credentials stay in custody-service (ADR-0004): the contracts and the client that
// other services depend on name no credential setting or field, and the client sends no
// Authorization header (ADR-0017). Comment lines are not checked. The build declares both
// source trees as inputs of this test, so an edit there runs it again.
class ContractsHoldNoCredentialTest {

  private static final Pattern CREDENTIAL = Pattern.compile(
    "(?i)token|secret|password|authorization|bearer|bitgo|api[-_]?key|credential");
  private static final List<Path> SHARED_SOURCES = List.of(
    Path.of("../custody-service-api/src/main"),
    Path.of("../custody-service-client/src/main"));

  @Test
  void shouldFindNoCredentialInTheContractsOrTheClient() throws IOException {
    // when
    var findings = new ArrayList<String>();
    for (var root : SHARED_SOURCES) {
      assertThat(root).isDirectory();
      findings.addAll(credentialLines(root));
    }

    // then
    assertThat(findings).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"String accessToken;", "  url: ${BITGO_EXPRESS_URL}", "headers.add(\"Authorization\", x);",
    "\"Bearer \" + token", "private String apiKey;", "client-secret: x"})
  void shouldRecogniseACredential(String line) {
    // when / then
    assertThat(CREDENTIAL.matcher(line).find()).isTrue();
  }

  private static List<String> credentialLines(Path root) throws IOException {
    var findings = new ArrayList<String>();
    try (Stream<Path> files = Files.walk(root)) {
      for (var file : files.filter(Files::isRegularFile).toList()) {
        var lines = Files.readAllLines(file);
        for (int i = 0; i < lines.size(); i++) {
          var line = lines.get(i);
          if (!line.trim().startsWith("//") && CREDENTIAL.matcher(line).find()) {
            findings.add("%s:%d: %s".formatted(file, i + 1, line.trim()));
          }
        }
      }
    }
    return findings;
  }
}
