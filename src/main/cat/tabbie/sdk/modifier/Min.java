package cat.tabbie.sdk.modifier;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.Optional;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.moment.Change;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import lombok.NonNull;

/**
 * Bounds a number parameter from below: a value less than this one is
 * refused, its default as the registry loads it, and each new value before
 * core keeps it. It sits on a {@link Parameter parameter} of a number type,
 * by its own rules beside it here, the first of which {@link Max} shares. A
 * method overriding the parameter keeps its bound.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.RECORD_COMPONENT})
@Ruled({Min.OnNumberParameter.class, Min.Bounds.class, Min.AtLeast.class})
public @interface Min {

  /**
   * Returns the least value the parameter takes.
   *
   * @return the bound, which the parameter may equal
   */
  long value();

  /**
   * A bound sits on a parameter, since only a parameter's value changes, and
   * on one of a number type. A record's field is judged as itself, not as the
   * accessor its annotations also reach.
   */
  record OnNumberParameter() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Use> value = switch (element) {
        case Method method when !(method.declaring() instanceof Type.Record) -> Optional.of(method.returns());
        case Component component -> Optional.of(component.type());
        default -> Optional.empty();
      };
      if (value.isEmpty()) {
        return Outcome.holds();
      }
      if (!element.has(Parameter.class)) {
        return Outcome.refused(Reason.Declaration.of(OnNumberParameter.class, element.display(),
            "%s is bounded, but isn't a parameter.")
            .withFix(new Fix.Help("Mark it @Parameter, or remove the bound.")));
      }
      return Outcome.Verdict.of(value
          .filter(use -> !Parameter.Declared.numeric(use))
          .map(use -> Reason.Declaration.of(OnNumberParameter.class, element.display(),
              "%s is bounded, but its type, %s, isn't a number.",
              use.named())
              .withFix(new Fix.Help("Bound only numbers, or remove the bound."))));
    }
  }

  /**
   * A parameter's least value.
   *
   * @param about the parameter, as declared
   * @param least the value
   */
  record Bound(@NonNull Element about, long least) implements Fact {
  }

  /**
   * Gives each parameter's least value, which what overrides it inherits.
   */
  record Bounds() implements Rule.Compile<Bound> {

    @Override
    public Outcome<Bound> process(@NonNull Element element) {
      return element.annotation(Min.class)
          .map(min -> Outcome.of(new Bound(element, Long.parseLong(min.strings("value").getFirst()))))
          .orElseGet(Outcome::holds);
    }

    @Override
    public List<Element> inheritsFrom(@NonNull Element element) {
      return element instanceof Method method ? List.copyOf(method.overridden()) : List.of();
    }
  }

  /**
   * A value is at least the bound, before it changes to it. Only a number is
   * judged, since anything else is {@link OnNumberParameter}'s to refuse.
   *
   * @param bounds each bound, as written or inherited
   * @param change the change about to happen
   */
  @Require(Bounds.class)
  record AtLeast(@Require(Bounds.class) @NonNull Relation<Bound> bounds, @NonNull Change.Before<?> change)
      implements Rule.Runtime.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(bounds.about(element)
          .filter(bound -> change.after() instanceof Number number && number.doubleValue() < bound.least())
          .map(bound -> Reason.Declaration.of(AtLeast.class, element.display(), "%s is at least %s, not %s.",
              bound.least(), change.after())
              .withFix(new Fix.Help(String.format("Give it %d or more.", bound.least())))));
    }
  }
}
