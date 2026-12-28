package cat.tabbie.sdk.modifier;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Document;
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
 * Bounds a number users give from below: a value less than this one is
 * refused. A parameter's default is judged as the registry loads it, and each
 * new value before core keeps it; a {@link Command command}'s word, before
 * the command runs. It sits on a {@link Parameter parameter}, as a method, a
 * record's field or a document, or on a command's word, of a number type,
 * by its own rules beside it here, the first of which {@link Max} shares. It
 * may have a fraction, but not on a whole number. A method overriding the
 * parameter keeps its bound.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.RECORD_COMPONENT, ElementType.TYPE})
@Ruled({Min.OnNumberUsersGive.class, Min.Bounds.class, Min.AtLeast.class})
public @interface Min {

  /**
   * Returns the least value it takes.
   *
   * @return the bound, which the value may equal
   */
  double value();

  /**
   * A bound sits on a number users give: a parameter, as a method, a
   * record's field or a document, or a command's word; and a bound on a whole
   * number is whole. A record's field is judged as itself, not as the
   * accessor its annotations also reach.
   */
  record OnNumberUsersGive() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Use> value = switch (element) {
        case Method method when !(method.declaring() instanceof Type.Record) -> Optional.of(method.returns());
        case Component component -> Optional.of(component.type());
        case Type type when Document.declared(type) -> type.argument(Document.class);
        default -> Optional.empty();
      };
      if (value.isEmpty()) {
        return Outcome.holds();
      }
      if (!element.has(Parameter.class) && !word(element)) {
        return Outcome.refused(Reason.Declaration.of(OnNumberUsersGive.class, element.display(),
            "%s is bounded, but users give it nothing: it is neither a parameter nor a command's word.")
            .withFix(new Fix.Help("Mark it @Parameter, or remove the bound.")));
      }
      if (!Parameter.Declared.numeric(value.get())) {
        return Outcome.refused(Reason.Declaration.of(OnNumberUsersGive.class, element.display(),
            "%s is bounded, but its type, %s, isn't a number.", value.get().named())
            .withFix(new Fix.Help("Bound only numbers, or remove the bound.")));
      }
      return Outcome.Verdict.of(Stream.of(Min.class, Max.class)
          .flatMap(bound -> element.annotation(bound).stream())
          .map(written -> Double.parseDouble(written.strings("value").getFirst()))
          .filter(bound -> bound != Math.rint(bound) && whole(value.get()))
          .findFirst()
          .map(bound -> Reason.Declaration.of(OnNumberUsersGive.class, element.display(),
              "%s is a whole number, but its bound, %s, has a fraction.",
              BigDecimal.valueOf(bound).stripTrailingZeros().toPlainString())
              .withFix(new Fix.Help("Bound it by a whole number, or give it a fractional type."))));
    }

    /**
     * Whether an element is a word of a command: a component of a record
     * implementing {@link Command}.
     *
     * @param element the element
     * @return true when it is
     */
    private static boolean word(Element element) {
      return element instanceof Component component
          && component.parent().filter(Type.class::isInstance).map(Type.class::cast)
              .filter(type -> type.is(Command.class))
              .isPresent();
    }

    /**
     * Whether a number type holds only whole numbers.
     *
     * @param use the type, as written
     * @return true when it has no fraction
     */
    private static boolean whole(Use use) {
      return Stream.of(float.class, Float.class, double.class, Double.class).noneMatch(use::is);
    }
  }

  /**
   * A number's least value.
   *
   * @param about the parameter or word, as declared
   * @param least the value
   */
  record Bound(@NonNull Element about, double least) implements Fact {

    /**
     * Writes the value as a message names it: as written, so a whole one
     * shows no fraction.
     *
     * @return such as {@code 0} or {@code 0.5}
     */
    public String written() {
      return BigDecimal.valueOf(least).stripTrailingZeros().toPlainString();
    }
  }

  /**
   * Gives each least value, which what overrides a parameter inherits.
   */
  record Bounds() implements Rule.Compile<Bound> {

    @Override
    public Outcome<Bound> process(@NonNull Element element) {
      return element.annotation(Min.class)
          .map(min -> Outcome.of(new Bound(element, Double.parseDouble(min.strings("value").getFirst()))))
          .orElseGet(Outcome::holds);
    }

    @Override
    public List<Element> inheritsFrom(@NonNull Element element) {
      return element instanceof Method method ? List.copyOf(method.overridden()) : List.of();
    }
  }

  /**
   * A value is at least the bound, before it is given. Only a number is
   * judged, since anything else is {@link OnNumberUsersGive}'s to refuse.
   *
   * @param bounds each bound, as written or inherited
   * @param given  the value about to be given
   */
  @Require(Bounds.class)
  record AtLeast(@Require(Bounds.class) @NonNull Relation<Bound> bounds, @NonNull Given<?> given)
      implements Rule.Runtime.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(bounds.about(element)
          .filter(bound -> given.value() instanceof Number number && number.doubleValue() < bound.least())
          .map(bound -> Reason.Declaration.of(AtLeast.class, element.display(), "%s is at least %s, not %s.",
              bound.written(), given.value())
              .withFix(new Fix.Help(String.format("Give it %s or more.", bound.written())))));
    }
  }
}
