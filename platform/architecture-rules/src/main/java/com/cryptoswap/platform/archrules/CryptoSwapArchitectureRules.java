package com.cryptoswap.platform.archrules;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.AccessTarget;
import com.tngtech.archunit.core.domain.AccessTarget.CodeUnitAccessTarget;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * The rules crypto-swap adds to the Architecture Standard's {@code ArchitectureTest}.
 *
 * <p>Each rule takes the service's base package, for example {@code com.cryptoswap.exchange}, and is checked
 * against the service's production classes. A rule passes when the packages it covers hold no class yet. A service
 * applies every rule through {@link #all(String)}, so a rule added here reaches every service.
 */
public final class CryptoSwapArchitectureRules {

  private static final Set<String> TYPES_WITH_NOW = Set.of(
    "java.time.Instant", "java.time.LocalDate", "java.time.LocalTime", "java.time.LocalDateTime",
    "java.time.OffsetDateTime", "java.time.OffsetTime", "java.time.ZonedDateTime", "java.time.Year",
    "java.time.YearMonth");
  private static final Set<String> SYSTEM_TIME_METHODS = Set.of("currentTimeMillis", "nanoTime");
  private static final Set<String> SYSTEM_CLOCK_FACTORIES = Set.of("systemUTC", "systemDefaultZone", "system");
  private static final Set<String> FLOATING_POINT_TYPES = Set.of("double", "float", "java.lang.Double",
    "java.lang.Float");
  private static final String CURRENCY_CODE = "com.neovisionaries.i18n.CurrencyCode";

  private CryptoSwapArchitectureRules() {
  }

  /** Every crypto-swap rule for the service whose base package is {@code basePackage}. */
  public static List<ArchRule> all(String basePackage) {
    return List.of(
      timeComesFromAnInjectedClock(basePackage),
      noBinaryFloatingPoint(basePackage),
      cryptoAndFiatAmountsStayApart(basePackage));
  }

  /**
   * Domain code and scheduled jobs never read the system clock; they are given a {@code Clock} (ADR-0011).
   * {@code now(Clock)} is allowed.
   */
  public static ArchRule timeComesFromAnInjectedClock(String basePackage) {
    return noClasses().that().resideInAnyPackage(basePackage + ".domain..", basePackage + ".application.job..")
      .should().accessTargetWhere(readsTheSystemClock())
      .allowEmptyShould(true)
      .as("Domain code and jobs should read the time only from an injected Clock (ADR-0011)");
  }

  /** Domain code, contracts and persistence models never declare a binary floating-point member (ADR-0013). */
  public static ArchRule noBinaryFloatingPoint(String basePackage) {
    return classes().that().resideInAnyPackage(
      basePackage + ".domain..", basePackage + ".api.model..", basePackage + ".infrastructure.db..")
      .should(declareNoFloatingPointMember())
      .allowEmptyShould(true)
      .as("Domain code, contracts and persistence models should not declare a double or float (ADR-0013)");
  }

  /**
   * A class that uses {@code CryptoAmount} or {@code Asset} never uses the fiat {@code Money} or
   * {@code CurrencyCode}, and the reverse (ADR-0013). The amount types are matched by name in
   * {@code domain.common.model}, so the rule holds before a service has them.
   */
  public static ArchRule cryptoAndFiatAmountsStayApart(String basePackage) {
    var model = basePackage + ".domain.common.model.";
    var cryptoTypes = Set.of(model + "CryptoAmount", model + "Asset");
    var fiatTypes = Set.of(model + "Money", CURRENCY_CODE);
    return classes().that().resideInAPackage(basePackage + "..")
      .should(useOnlyOneOf(cryptoTypes, fiatTypes))
      .allowEmptyShould(true)
      .as("A class should not use both a crypto amount type and a fiat amount type (ADR-0013)");
  }

  private static DescribedPredicate<JavaAccess<?>> readsTheSystemClock() {
    return DescribedPredicate.describe("reads the system clock", access -> {
      AccessTarget target = access.getTarget();
      return target instanceof CodeUnitAccessTarget codeUnit && readsTheSystemClock(codeUnit);
    });
  }

  private static boolean readsTheSystemClock(CodeUnitAccessTarget target) {
    var owner = target.getOwner().getName();
    var name = target.getName();
    var parameters = target.getRawParameterTypes().stream().map(JavaClass::getName).toList();
    if (TYPES_WITH_NOW.contains(owner) && name.equals("now")) {
      return parameters.isEmpty() || parameters.equals(List.of("java.time.ZoneId"));
    }
    return switch (owner) {
      case "java.lang.System" -> SYSTEM_TIME_METHODS.contains(name);
      case "java.time.Clock" -> SYSTEM_CLOCK_FACTORIES.contains(name);
      case "java.util.Date" -> name.equals("<init>") && parameters.isEmpty();
      case "java.util.Calendar" -> name.equals("getInstance");
      default -> false;
    };
  }

  private static ArchCondition<JavaClass> declareNoFloatingPointMember() {
    return new ArchCondition<>("declare no field, parameter or return value of type double or float") {

      @Override
      public void check(JavaClass javaClass, ConditionEvents events) {
        for (JavaField field : javaClass.getFields()) {
          report(events, field.getType(), "Field <%s>".formatted(field.getFullName()));
        }
        for (JavaCodeUnit codeUnit : javaClass.getCodeUnits()) {
          for (JavaType parameter : codeUnit.getParameterTypes()) {
            report(events, parameter, "A parameter of <%s>".formatted(codeUnit.getFullName()));
          }
          report(events, codeUnit.getReturnType(), "The return value of <%s>".formatted(codeUnit.getFullName()));
        }
      }

      private void report(ConditionEvents events, JavaType type, String member) {
        var floatingPoint = both(namesOf(type.getAllInvolvedRawTypes()), FLOATING_POINT_TYPES);
        if (!floatingPoint.isEmpty()) {
          events.add(SimpleConditionEvent.violated(type,
            "%s uses %s; use BigDecimal".formatted(member, String.join(", ", floatingPoint))));
        }
      }
    };
  }

  private static ArchCondition<JavaClass> useOnlyOneOf(Set<String> cryptoTypes, Set<String> fiatTypes) {
    return new ArchCondition<>("use crypto amount types or fiat amount types, not both") {

      @Override
      public void check(JavaClass javaClass, ConditionEvents events) {
        var used = namesOf(javaClass.getDirectDependenciesFromSelf().stream()
          .map(dependency -> dependency.getTargetClass().getBaseComponentType())
          .collect(Collectors.toSet()));
        used = union(used, Set.of(javaClass.getName()));
        var crypto = both(used, cryptoTypes);
        var fiat = both(used, fiatTypes);
        if (!crypto.isEmpty() && !fiat.isEmpty()) {
          events.add(SimpleConditionEvent.violated(javaClass, "Class <%s> uses crypto %s beside fiat %s".formatted(
            javaClass.getName(), simpleNames(crypto), simpleNames(fiat))));
        }
      }
    };
  }

  private static Set<String> namesOf(Set<JavaClass> types) {
    return types.stream().map(JavaClass::getName).collect(Collectors.toSet());
  }

  private static Set<String> union(Set<String> left, Set<String> right) {
    var union = new TreeSet<>(left);
    union.addAll(right);
    return union;
  }

  /** The names in both sets, sorted so that messages are stable. */
  private static Set<String> both(Set<String> left, Set<String> right) {
    var both = new TreeSet<>(left);
    both.retainAll(right);
    return both;
  }

  private static String simpleNames(Set<String> typeNames) {
    return typeNames.stream()
      .map(name -> name.substring(name.lastIndexOf('.') + 1))
      .collect(Collectors.joining(", "));
  }
}
