package com.cryptoswap.exchange;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.DEFINED_PORT;

import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base class of every business test: the whole service listening on its real port, called from the outside,
 * against the MySQL and Kafka containers.
 */
@SpringBootTest(webEnvironment = DEFINED_PORT)
@ActiveProfiles("test")
@DirtiesContext
@Import(TestcontainersConfiguration.class)
public abstract class BusinessTest {

  protected static final String SERVICE_URL = "http://localhost:8080";
}
