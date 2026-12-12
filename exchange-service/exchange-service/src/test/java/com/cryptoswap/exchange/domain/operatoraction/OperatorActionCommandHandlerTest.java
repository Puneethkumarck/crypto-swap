package com.cryptoswap.exchange.domain.operatoraction;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OperatorActionCommandHandlerTest {

  private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC);
  private static final OperatorActionSubject SUBJECT = new OperatorActionSubject(SubjectType.UNASSIGNED_DEPOSIT,
    "7c2e9f41-3b6a-4d8e-a1f0-5e9b2c7d4a63");

  @Mock
  private OperatorActionRepository actions;

  private OperatorActionCommandHandler handler;

  @BeforeEach
  void createHandler() {
    handler = new OperatorActionCommandHandler(actions, CLOCK);
  }

  @Test
  void shouldRecordAReturnRefusedByScreening() {
    // given
    var captor = ArgumentCaptor.forClass(OperatorAction.class);

    // when
    handler.recordReturnRefused(ALICE_USER, SUBJECT, "Sender asked for it back");

    // then
    then(actions).should().save(captor.capture());
    assertThat(captor.getValue()).usingRecursiveComparison()
      .ignoringFields("id", "publicId")
      .isEqualTo(OperatorAction.record(ALICE_USER, OperatorActionType.RETURN_DESTINATION_REFUSED, SUBJECT,
        "Sender asked for it back", CLOCK));
  }
}
