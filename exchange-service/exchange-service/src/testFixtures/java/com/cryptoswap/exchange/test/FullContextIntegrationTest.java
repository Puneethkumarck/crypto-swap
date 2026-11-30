package com.cryptoswap.exchange.test;

import tools.jackson.databind.ObjectMapper;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base class of every integration test: the full Spring context against the MySQL and Kafka containers.
 *
 * <p>A test takes its beans through an {@code @Autowired} constructor and passes the {@code ObjectMapper} up, because
 * the architecture rules forbid field injection in fixtures as well.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class FullContextIntegrationTest {

  protected final ObjectMapper objectMapper;

  protected FullContextIntegrationTest(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }
}
