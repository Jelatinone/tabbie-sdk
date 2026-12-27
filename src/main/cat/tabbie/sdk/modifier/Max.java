package cat.tabbie.sdk.modifier;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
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
 * Bounds a number parameter from above: a value greater than this one is
 * refused, its default as the registry loads it, and each new value before
 * core keeps it. It sits on a {@link Parameter parameter} of a number type,
 * by the rule it shares with {@link Min}, and its own beside it here. A method
 * overriding the parameter keeps its bound.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.RECORD_COMPONENT})
@Ruled({Min.OnNumberParameter.class, Max.Bounds.class, Max.AtMost.class})
public @interface Max {

  /**
   * Returns the greatest value the parameter takes.
   *
   * @return the bound, which the parameter may equal
   */
  long value();

  /**
   * A parameter's greatest value.
   *
   * @param about the parameter, as declared
   * @param most  the value
   */
  record Bound(@NonNull Element about, long most) implements Fact {
  }

  /**
   * Gives each parameter's greatest value, which what overrides it inherits.
   */
  record Bounds() implements Rule.Compile<Bound> {

    @Override
    public Outcome<Bound> process(@NonNull Element element) {
      return element.annotation(Max.class)
          .map(max -> Outcome.of(new Bound(element, Long.parseLong(max.strings("value").getFirst()))))
          .orElseGet(Outcome::holds);
    }

    @Override
    public List<Element> inheritsFrom(@NonNull Element element) {
      return element instanceof Method method ? List.copyOf(method.overridden()) : List.of();
    }
  }

  /**
   * A value is at most the bound, before it changes to it. Only a number is
   * judged, since anything else is {@link Min.OnNumberParameter}'s to refuse.
   *
   * @param bounds each bound, as written or inherited
   * @param change the change about to happen
   */
  @Require(Bounds.class)
  record AtMost(@Require(Bounds.class) @NonNull Relation<Bound> bounds, @NonNull Change.Before<?> change)
      implements Rule.Runtime.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(bounds.about(element)
          .filter(bound -> change.after() instanceof Number number && number.doubleValue() > bound.most())
          .map(bound -> Reason.Declaration.of(AtMost.class, element.display(), "%s is at most %s, not %s.",
              bound.most(), change.after())
              .withFix(new Fix.Help(String.format("Give it %d or less.", bound.most())))));
    }
  }
}
