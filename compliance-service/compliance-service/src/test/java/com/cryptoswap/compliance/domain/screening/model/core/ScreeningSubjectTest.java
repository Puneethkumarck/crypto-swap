package com.cryptoswap.compliance.domain.screening.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScreeningSubjectTest {

  private static final UUID SOME_ID = UUID.fromString("7c2e9f41-3b6a-4d8e-a1f0-5e9b2c7d4a63");

  @Test
  void shouldNameAnExchangeOrAnUnassignedDeposit() {
    // when
    var actual = List.of(ScreeningSubject.exchange(SOME_ID), ScreeningSubject.unassignedDeposit(SOME_ID));

    // then
    assertThat(actual).containsExactly(new ScreeningSubject(SOME_ID, null), new ScreeningSubject(null, SOME_ID));
  }

  @Test
  void shouldRefuseBothOrNeither() {
    // then
    assertThatThrownBy(() -> new ScreeningSubject(SOME_ID, SOME_ID)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ScreeningSubject(null, null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldSayWhatItNames() {
    // when
    var actual = List.of(ScreeningSubject.exchange(SOME_ID).toString(),
      ScreeningSubject.unassignedDeposit(SOME_ID).toString());

    // then
    assertThat(actual).containsExactly("Exchange " + SOME_ID, "unassigned deposit " + SOME_ID);
  }
}
