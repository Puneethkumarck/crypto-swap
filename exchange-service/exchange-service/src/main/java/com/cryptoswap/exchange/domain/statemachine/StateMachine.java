package com.cryptoswap.exchange.domain.statemachine;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

// The table of an aggregate's lifecycle (Architecture standard): each declared pair of states maps to
// the action that builds the event the transition publishes, or none. Each aggregate holds one static
// instance; an undeclared pair throws the aggregate's own exception.
public final class StateMachine<S extends Enum<?>, T extends StateProvider<S>> {

  // A declared pair of states.
  public record Transition<S>(S from, S to) {
  }

  private final Map<Transition<S>, Function<T, @Nullable StateChangedEvent>> actions;
  private final BiFunction<T, S, RuntimeException> exceptionProvider;

  private StateMachine(Map<Transition<S>, Function<T, @Nullable StateChangedEvent>> actions,
    BiFunction<T, S, RuntimeException> exceptionProvider) {
    this.actions = Map.copyOf(actions);
    this.exceptionProvider = exceptionProvider;
  }

  public static <S extends Enum<?>, T extends StateProvider<S>> Builder<S, T> builder() {
    return new Builder<>();
  }

  // An action for a transition that publishes nothing.
  public static <T> Function<T, @Nullable StateChangedEvent> noAction() {
    return subject -> null;
  }

  // The action of the transition from the subject's current state to toState; throws the provided
  // exception when the pair is not declared.
  public Function<T, @Nullable StateChangedEvent> getTransitionAction(T subject, S toState) {
    var action = actions.get(new Transition<>(subject.getCurrentState(), toState));
    if (action == null) {
      throw exceptionProvider.apply(subject, toState);
    }
    return action;
  }

  // Every declared pair, so a test can prove the machine allows exactly its listed transitions.
  public Set<Transition<S>> transitions() {
    return actions.keySet();
  }

  public static final class Builder<S extends Enum<?>, T extends StateProvider<S>> {

    private final Map<Transition<S>, Function<T, @Nullable StateChangedEvent>> actions = new LinkedHashMap<>();
    private @Nullable BiFunction<T, S, RuntimeException> exceptionProvider;
    // The first pair declared twice; build() refuses the table when there is one.
    private @Nullable Transition<S> duplicate;

    private Builder() {
    }

    public Builder<S, T> withExceptionProvider(BiFunction<T, S, RuntimeException> provider) {
      this.exceptionProvider = Objects.requireNonNull(provider, "provider");
      return this;
    }

    public Builder<S, T> withTransition(S from, S to, Function<T, @Nullable StateChangedEvent> action) {
      var transition = new Transition<>(from, to);
      if (actions.putIfAbsent(transition, Objects.requireNonNull(action, "action")) != null && duplicate == null) {
        duplicate = transition;
      }
      return this;
    }

    public Builder<S, T> withTransitionsFrom(S from, Set<S> to, Function<T, @Nullable StateChangedEvent> action) {
      to.forEach(target -> withTransition(from, target, action));
      return this;
    }

    // Throws IllegalStateException when a pair was declared twice or no exception provider was given.
    public StateMachine<S, T> build() {
      if (duplicate != null) {
        throw new IllegalStateException(
          "Transition %s -> %s is declared twice".formatted(duplicate.from(), duplicate.to()));
      }
      if (exceptionProvider == null) {
        throw new IllegalStateException("A state machine needs an exception provider");
      }
      return new StateMachine<>(actions, exceptionProvider);
    }
  }
}
