package com.cryptoswap.exchange.domain.creationpause.model.core;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// What a creation pause covers: all pairs, or one ordered pair. Its reference, ALL or BTC-ETH, names
// it in storage and in the audit trail.
public record CreationScope(@Nullable Pair pair) {

  public static final CreationScope ALL = new CreationScope(null);

  private static final String ALL_REFERENCE = "ALL";
  private static final List<Pair> PAIRS = Pair.all();

  // All pairs first, then the pairs in Pair.all()'s order.
  public static final Comparator<CreationScope> ORDER = Comparator.comparingInt(CreationScope::position);

  public static CreationScope of(Pair pair) {
    return new CreationScope(Objects.requireNonNull(pair, "pair"));
  }

  // The scopes whose pause refuses a creation of the pair: all pairs, and the pair itself.
  public static List<CreationScope> covering(Pair pair) {
    return List.of(ALL, of(pair));
  }

  // Reads a reference back; throws IllegalArgumentException for one no scope has.
  public static CreationScope parse(String reference) {
    if (ALL_REFERENCE.equals(reference)) {
      return ALL;
    }
    var sides = reference.split("-", -1);
    if (sides.length != 2) {
      throw new IllegalArgumentException("No creation scope is %s".formatted(reference));
    }
    return of(new Pair(Asset.valueOf(sides[0]), Asset.valueOf(sides[1])));
  }

  public String reference() {
    return pair == null ? ALL_REFERENCE : pair.send() + "-" + pair.receive();
  }

  public OperatorActionSubject subject() {
    return new OperatorActionSubject(SubjectType.CREATION, reference());
  }

  private int position() {
    return pair == null ? -1 : PAIRS.indexOf(pair);
  }

  @Override
  public String toString() {
    return pair == null ? "all pairs" : pair.toString();
  }
}
