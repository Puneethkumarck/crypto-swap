package com.cryptoswap.exchange.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.api.model.ApiError;
import lombok.NoArgsConstructor;
import java.util.Map;
import java.util.UUID;

// What compliance-service answers exchange-service.
@NoArgsConstructor(access = PRIVATE)
public final class ComplianceServiceFixtures {

  // A compliance-service error body whose message is its reason phrase.
  public static ApiError complianceApiError(String code, String status) {
    return new ApiError(code, status, status, new ApiError.Detail("https://errors.test/compliance/" + code,
      Map.of()));
  }

  // A screening answer about the Exchange that carries no decision.
  public static String screeningLackingADecision(UUID exchangeId) {
    return """
      {"exchangeId":"%s"}""".formatted(exchangeId);
  }

  // A screening answer with a decision that names no Exchange.
  public static String screeningNamingNoExchange() {
    return """
      {"decision":"PROCEED"}""";
  }

  // The Exchange's compliance record without its list of Recipient Address screenings.
  public static String recordLackingAList(UUID exchangeId) {
    return """
      {"exchangeId":"%s","depositScreenings":[],"reviewDecisions":[],"kycDocuments":[]}""".formatted(exchangeId);
  }
}
