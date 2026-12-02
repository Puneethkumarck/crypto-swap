package com.cryptoswap.exchange.domain.statemachine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StateMachineTest {

  private static final UUID ID = UUID.fromString("0b8d3f0e-6a3c-4c41-9d2f-7c1d2a5e9f10");

  private enum Light {
    RED, GREEN, AMBER, OFF
  }

  private record Lamp(Light state) implements StateProvider<Light> {

    @Override
    public UUID getIdentifier() {
      return ID;
    }

    @Override
    public Light getCurrentState() {
      return state;
    }
  }

  private record Switched(UUID publicId, Light to) implements StateChangedEvent {
  }

  private static final class LampException extends RuntimeException {

    private LampException(Lamp lamp, Light target) {
      super(lamp.getCurrentState() + " to " + target);
    }
  }

  private static StateMachine.Builder<Light, Lamp> lights() {
    return StateMachine.<Light, Lamp>builder().withExceptionProvider(LampException::new);
  }

  @Test
  void shouldGiveTheActionOfADeclaredTransition() {
    // given
    var machine = lights().withTransition(Light.RED, Light.GREEN, lamp -> new Switched(lamp.getIdentifier(),
      Light.GREEN)).build();

    // when
    var event = machine.getTransitionAction(new Lamp(Light.RED), Light.GREEN).apply(new Lamp(Light.GREEN));

    // then
    assertThat(event).isEqualTo(new Switched(ID, Light.GREEN));
  }

  @Test
  void shouldGiveTheSameActionForEveryTargetDeclaredFromOneState() {
    // given
    var machine = lights().withTransitionsFrom(Light.GREEN, Set.of(Light.AMBER, Light.OFF),
      lamp -> new Switched(lamp.getIdentifier(), lamp.getCurrentState())).build();

    // when
    var toAmber = machine.getTransitionAction(new Lamp(Light.GREEN), Light.AMBER).apply(new Lamp(Light.AMBER));
    var toOff = machine.getTransitionAction(new Lamp(Light.GREEN), Light.OFF).apply(new Lamp(Light.OFF));

    // then
    assertThat(toAmber).isEqualTo(new Switched(ID, Light.AMBER));
    assertThat(toOff).isEqualTo(new Switched(ID, Light.OFF));
  }

  @Test
  void shouldEmitNothingForATransitionWithNoAction() {
    // given
    var machine = lights().withTransition(Light.RED, Light.OFF, StateMachine.noAction()).build();

    // when
    var event = machine.getTransitionAction(new Lamp(Light.RED), Light.OFF).apply(new Lamp(Light.OFF));

    // then
    assertThat(event).isNull();
  }

  @Test
  void shouldThrowTheProvidedExceptionForAnUndeclaredTransition() {
    // given
    var machine = lights().withTransition(Light.RED, Light.GREEN, StateMachine.noAction()).build();

    // when / then
    assertThatThrownBy(() -> machine.getTransitionAction(new Lamp(Light.GREEN), Light.RED))
      .isInstanceOf(LampException.class)
      .hasMessage("GREEN to RED");
  }

  @Test
  void shouldAllowExactlyTheDeclaredPairs() {
    // given
    var machine = lights().withTransition(Light.RED, Light.GREEN, StateMachine.noAction())
      .withTransitionsFrom(Light.GREEN, Set.of(Light.AMBER, Light.OFF), StateMachine.noAction()).build();

    // when
    var allowed = machine.transitions();

    // then
    assertThat(allowed).containsExactlyInAnyOrder(new StateMachine.Transition<>(Light.RED, Light.GREEN),
      new StateMachine.Transition<>(Light.GREEN, Light.AMBER), new StateMachine.Transition<>(Light.GREEN, Light.OFF));
  }

  @Test
  void shouldRefuseAPairDeclaredTwice() {
    // given
    var builder = lights().withTransition(Light.RED, Light.GREEN, StateMachine.noAction())
      .withTransitionsFrom(Light.RED, Set.of(Light.GREEN), StateMachine.noAction());

    // when / then
    assertThatThrownBy(builder::build)
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Transition RED -> GREEN is declared twice");
  }

  @Test
  void shouldRefuseAMachineWithNoExceptionProvider() {
    // given
    var builder = StateMachine.<Light, Lamp>builder().withTransition(Light.RED, Light.GREEN,
      StateMachine.noAction());

    // when / then
    assertThatThrownBy(builder::build)
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("A state machine needs an exception provider");
  }
}
