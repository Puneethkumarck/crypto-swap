package com.cryptoswap.exchange.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.api.model.ApiError;
import lombok.NoArgsConstructor;
import java.util.Map;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class ComplianceServiceFixtures {

  public static ApiError complianceApiError(String code, String status) {
    return new ApiError(code, status, status, new ApiError.Detail("https://errors.test/compliance/" + code,
      Map.of()));
  }

  public static String screeningLackingADecision(UUID exchangeId) {
    return """
      {"exchangeId":"%s"}""".formatted(exchangeId);
  }

  public static String screeningNamingNoExchange() {
    return """
      {"decision":"PROCEED"}""";
  }

  public static String recordLackingAList(UUID exchangeId) {
    return """
      {"exchangeId":"%s","depositScreenings":[],"reviewDecisions":[],"kycDocuments":[]}""".formatted(exchangeId);
  }
}
