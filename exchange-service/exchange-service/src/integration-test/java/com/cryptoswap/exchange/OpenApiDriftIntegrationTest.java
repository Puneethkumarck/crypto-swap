package com.cryptoswap.exchange;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.application.controller.guest.argumentresolver.ClientAddressHeader;
import com.cryptoswap.exchange.application.controller.guest.argumentresolver.IdempotencyKeyHeader;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

// The guest API's OpenAPI document, generated from the routes the service maps and compared with
// the committed one, which the website's client is generated from. springdoc is on the integration
// test classpath only and switched on for this context alone, so production serves no docs route.
// The security chain is left out, as it refuses that route like any other.
@AutoConfigureMockMvc(addFilters = false)
@TestPropertySource(properties = {"springdoc.api-docs.enabled=true", "springdoc.paths-to-match=/v1/guest/**"})
class OpenApiDriftIntegrationTest extends FullContextIntegrationTest {

  // Relative to the project directory, where Gradle runs the tests.
  static final Path COMMITTED = Path.of("../openapi/guest-api.json");
  static final Path GENERATED = Path.of("build/openapi/guest-api.json");

  // Keys sorted at every level, two-space indentation, a final newline: the same routes always give
  // the same bytes.
  private static final JsonMapper STABLE_JSON = JsonMapper.builder()
    .enable(SerializationFeature.INDENT_OUTPUT)
    .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
    .build();

  private final MockMvc mockMvc;

  // The document's title and version; springdoc takes the rest from the routes.
  @TestConfiguration(proxyBeanMethods = false)
  static class DocumentInfo {

    @Bean
    OpenAPI guestApi() {
      return new OpenAPI().info(new Info().title("crypto-swap guest API").version("v1")
        .description("What a Guest needs before creating an Exchange, with no account (ADR-0012)."));
    }

    // What springdoc cannot read from the code. The Idempotency-Key is read by IdempotencyKeyArgumentResolver,
    // not @RequestHeader, so it is described here as the required header it is. X-Client-IP, read by
    // ClientAddressArgumentResolver, is left out: the ingress sets it and the browser never sends it (ADR-0027).
    // The creation sets its status at run time: 201 for a new Exchange and 200 for a replay
    // (GuestExchangeController), both with the Exchange.
    @Bean
    OperationCustomizer guestRouteDetails() {
      SpringDocUtils.getConfig().addAnnotationsToIgnore(IdempotencyKeyHeader.class, ClientAddressHeader.class);
      return (operation, handlerMethod) -> {
        for (var parameter : handlerMethod.getMethodParameters()) {
          if (parameter.hasParameterAnnotation(IdempotencyKeyHeader.class)) {
            operation.addParametersItem(new HeaderParameter().name(GuestRoutes.IDEMPOTENCY_KEY_HEADER).required(true)
              .schema(new StringSchema()));
          }
        }
        if ("createExchange".equals(operation.getOperationId())) {
          var replayed = operation.getResponses().get("200");
          operation.getResponses().addApiResponse("201", new ApiResponse().description("Created")
            .content(replayed.getContent()));
        }
        return operation;
      };
    }
  }

  @Autowired
  OpenApiDriftIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper);
    this.mockMvc = mockMvc;
  }

  @Test
  void shouldMatchTheCommittedDocument() throws Exception {
    // given
    var generated = generate();
    write(GENERATED, generated);

    // when
    var committed = Files.exists(COMMITTED) ? Files.readString(COMMITTED, StandardCharsets.UTF_8) : "";

    // then
    assertThat(committed)
      .withFailMessage("""
        The committed OpenAPI document is out of date. Review the generated one and copy it over:
          cp exchange-service/exchange-service/%s exchange-service/openapi/guest-api.json""", GENERATED)
      .isEqualTo(generated);
  }

  @Test
  void shouldListOnlyTheGuestRoutesAndNoServer() throws Exception {
    // when
    var document = STABLE_JSON.readValue(generate(), new TypeReference<Map<String, Object>>() {
    });

    // then
    assertThat(document).doesNotContainKey("servers");
    assertThat(((Map<?, ?>) document.get("paths")).keySet().stream().map(String::valueOf).toList())
      .containsExactlyInAnyOrder("/v1/guest/assets",
        "/v1/guest/pairs", "/v1/guest/limits", "/v1/guest/estimates", "/v1/guest/exchanges",
        "/v1/guest/exchanges/{exchangeId}", "/v1/guest/exchanges/{exchangeId}/refund-address",
        "/v1/guest/exchanges/{exchangeId}/approval");
  }

  @Test
  void shouldDescribeTheCreationsKeyAndBothAnswers() throws Exception {
    // when
    var document = STABLE_JSON.readTree(generate());

    // then
    var creation = document.at("/paths/~1v1~1guest~1exchanges/post");
    assertThat(new CreationDescription(creation.at("/parameters/0/in").asString(),
      creation.at("/parameters/0/name").asString(), creation.at("/parameters/0/required").asBoolean(),
      creation.at("/responses/200/content/application~1json/schema/$ref").asString(),
      creation.at("/responses/201/content/application~1json/schema/$ref").asString()))
      .isEqualTo(new CreationDescription("header", GuestRoutes.IDEMPOTENCY_KEY_HEADER, true,
        "#/components/schemas/ExchangeResponse", "#/components/schemas/ExchangeResponse"));
  }

  @Test
  void shouldLeaveTheClientAddressHeaderOut() throws Exception {
    // when
    var document = generate();

    // then
    assertThat(document).doesNotContain(GuestRoutes.CLIENT_IP_HEADER).doesNotContain("ClientAddress");
  }

  private record CreationDescription(String keyIn, String keyName, boolean keyRequired, String replayed,
    String created) {
  }

  // The server address springdoc derives from the request is left out: it says nothing about the API.
  private String generate() throws Exception {
    var body = mockMvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
    var document = new TreeMap<>(STABLE_JSON.readValue(body, new TypeReference<Map<String, Object>>() {
    }));
    document.remove("servers");
    return STABLE_JSON.writeValueAsString(document) + "\n";
  }

  private static void write(Path path, String content) throws IOException {
    Files.createDirectories(path.toAbsolutePath().getParent());
    Files.writeString(path, content, StandardCharsets.UTF_8);
  }
}
