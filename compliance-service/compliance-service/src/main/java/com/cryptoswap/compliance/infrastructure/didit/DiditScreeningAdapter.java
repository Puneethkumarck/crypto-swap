package com.cryptoswap.compliance.infrastructure.didit;

import com.cryptoswap.compliance.application.config.DiditProperties;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.ScreeningProvider;
import com.cryptoswap.compliance.domain.screening.ScreeningResult;
import lombok.extern.slf4j.Slf4j;
import java.net.http.HttpClient;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// Maps Didit's vocabulary onto clear, flagged or unavailable; what a result means is the Compliance policy's.
@Slf4j
@Component
class DiditScreeningAdapter implements ScreeningProvider {

  private static final String WALLET_SCREENING_PATH = "/v3/wallet-screening/";
  private static final String SCREENED = "SCREENED";

  private final RestClient restClient;
  private final Set<String> flaggedSeverities;

  DiditScreeningAdapter(DiditProperties properties) {
    // HTTP/1.1: the JDK client's cleartext HTTP/2 upgrade is reset by some servers, WireMock among them.
    var httpClient = HttpClient.newBuilder()
      .version(HttpClient.Version.HTTP_1_1)
      .connectTimeout(properties.connectTimeout())
      .build();
    var requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(properties.readTimeout());
    this.restClient = RestClient.builder()
      .baseUrl(properties.baseUrl())
      .requestFactory(requestFactory)
      .defaultHeader("x-api-key", properties.apiKey())
      .build();
    this.flaggedSeverities = Set.copyOf(properties.flaggedSeverities());
  }

  @Override
  public ScreeningResult screenAddress(Asset asset, String address) {
    try {
      var response = restClient.post()
        .uri(WALLET_SCREENING_PATH)
        .contentType(MediaType.APPLICATION_JSON)
        .body(new DiditWalletScreeningRequest(address, blockchainOf(asset)))
        .retrieve()
        .body(DiditWalletScreeningResponse.class);
      return resultOf(response);
    } catch (RestClientException e) {
      log.warn("Didit wallet screening failed for {}: {}", asset, e.getMessage());
      return ScreeningResult.UNAVAILABLE;
    }
  }

  // Didit screens USDT and USDC (ERC-20) as addresses on Ethereum.
  private static String blockchainOf(Asset asset) {
    return switch (asset) {
      case BTC -> "BTC";
      case ETH, USDT, USDC -> "ETH";
    };
  }

  private ScreeningResult resultOf(@Nullable DiditWalletScreeningResponse response) {
    if (response == null || !SCREENED.equals(response.status())) {
      log.warn("Didit did not screen the address: status {}", response == null ? null : response.status());
      return ScreeningResult.UNAVAILABLE;
    }
    var severity = response.severity();
    if (Boolean.TRUE.equals(response.sanctionsHit()) || (severity != null && flaggedSeverities.contains(severity))) {
      return ScreeningResult.FLAGGED;
    }
    return ScreeningResult.CLEAR;
  }
}
