package cat.tabbie.sdk.modifier;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.math.BigDecimal;
import java.util.List;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.moment.Command;
import cat.tabbie.sdk.moment.Given;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import lombok.NonNull;

/**
 * Bounds a number users give from above: a value greater than this one is
 * refused. A parameter's default is judged as the registry loads it, and each
 * new value before core keeps it; a {@link Command command}'s word, before
 * the command runs. It sits on a {@link Parameter parameter}, as a method, a
 * record's field or a document, or on a command's word, of a number type, by
 * the rule it shares with {@link Min}, and its own beside it here. It may
 * have a fraction, but not on a whole number. A method overriding the
 * parameter keeps its bound.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.RECORD_COMPONENT, ElementType.TYPE})
@Ruled({Min.OnNumberUsersGive.class, Max.Bounds.class, Max.AtMost.class})
public @interface Max {

  /**
   * Returns the greatest value it takes.
   *
   * @return the bound, which the value may equal
   */
  double value();

  /**
   * A number's greatest value.
   *
   * @param about the parameter or word, as declared
   * @param most  the value
   */
  record Bound(@NonNull Element about, double most) implements Fact {

    /**
     * Writes the value as a message names it: as written, so a whole one
     * shows no fraction.
     *
     * @return such as {@code 20} or {@code 2.5}
     */
    public String written() {
      return BigDecimal.valueOf(most).stripTrailingZeros().toPlainString();
    }
  }

  /**
   * Gives each greatest value, which what overrides a parameter inherits.
   */
  record Bounds() implements Rule.Compile<Bound> {

    @Override
    public Outcome<Bound> process(@NonNull Element element) {
      return element.annotation(Max.class)
          .map(max -> Outcome.of(new Bound(element, Double.parseDouble(max.strings("value").getFirst()))))
          .orElseGet(Outcome::holds);
    }

    @Override
    public List<Element> inheritsFrom(@NonNull Element element) {
      return element instanceof Method method ? List.copyOf(method.overridden()) : List.of();
    }
  }

  /**
   * A value is at most the bound, before it is given. Only a number is
   * judged, since anything else is {@link Min.OnNumberUsersGive}'s to refuse.
   *
   * @param bounds each bound, as written or inherited
   * @param given  the value about to be given
   */
  @Require(Bounds.class)
  record AtMost(@Require(Bounds.class) @NonNull Relation<Bound> bounds, @NonNull Given<?> given)
      implements Rule.Runtime.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(bounds.about(element)
          .filter(bound -> given.value() instanceof Number number && number.doubleValue() > bound.most())
          .map(bound -> Reason.Declaration.of(AtMost.class, element.display(), "%s is at most %s, not %s.",
              bound.written(), given.value())
              .withFix(new Fix.Help(String.format("Give it %s or less.", bound.written())))));
    }
  }
}
