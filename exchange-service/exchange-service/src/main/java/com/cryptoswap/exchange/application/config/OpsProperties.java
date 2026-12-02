package com.cryptoswap.exchange.application.config;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

// operators: the operators admitted to the Ops Console routes (ADR-0025), each written
// <name>:<sha256-hex of the key>, comma-separated, from OPS_OPERATORS. Only the hash of a key is ever
// configured. The service does not start with an entry it cannot read; an error names the entry's
// position, never its hash. No entries admits no one.
@ConfigurationProperties("application.ops")
public record OpsProperties(@DefaultValue List<String> operators) {

  // Fits the changed_by and operator columns, and reads safely in an audit record.
  private static final Pattern NAME = Pattern.compile("[A-Za-z0-9._@-]{1,64}");
  private static final Pattern KEY_HASH = Pattern.compile("[0-9a-f]{64}");

  // An operator's name and the SHA-256 of their key, as 64 lower-case hexadecimal characters.
  public record OperatorEntry(String name, String keyHash) {

    public OperatorEntry {
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(keyHash, "keyHash");
    }

    // Never the hash, so a log line cannot carry it.
    @Override
    public String toString() {
      return "OperatorEntry[name=%s]".formatted(name);
    }
  }

  public OpsProperties {
    operators = List.copyOf(operators);
    parse(operators);
  }

  public List<OperatorEntry> entries() {
    return parse(operators);
  }

  private static List<OperatorEntry> parse(List<String> operators) {
    var entries = new ArrayList<OperatorEntry>();
    var names = new HashSet<String>();
    var hashes = new HashSet<String>();
    for (var index = 0; index < operators.size(); index++) {
      var position = index + 1;
      var entry = operators.get(index).strip();
      var separator = entry.indexOf(':');
      if (separator < 0) {
        throw invalid(position, "is not <name>:<sha256-hex>");
      }
      var name = entry.substring(0, separator);
      var keyHash = entry.substring(separator + 1);
      if (!NAME.matcher(name).matches()) {
        throw invalid(position, "has a name that is not 1 to 64 letters, digits, '.', '_', '-' or '@'");
      }
      if (!KEY_HASH.matcher(keyHash).matches()) {
        throw invalid(position, "has a key hash that is not 64 lower-case hexadecimal characters");
      }
      if (!names.add(name)) {
        throw invalid(position, "repeats the name of an earlier entry");
      }
      if (!hashes.add(keyHash)) {
        throw invalid(position, "repeats the key hash of an earlier entry");
      }
      entries.add(new OperatorEntry(name, keyHash));
    }
    return List.copyOf(entries);
  }

  private static IllegalArgumentException invalid(int position, String problem) {
    return new IllegalArgumentException("application.ops.operators entry %d %s".formatted(position, problem));
  }
}
