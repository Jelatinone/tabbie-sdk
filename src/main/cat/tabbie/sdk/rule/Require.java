package cat.tabbie.sdk.rule;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import lombok.NonNull;

/**
 * Names the rules a rule needs, which run before it.
 *
 * <p>
 * On one of its components, it says which rule gives the {@link Fact} the
 * component takes, and the component's type says how much of it:
 * <ul>
 * <li><b>the fact</b>: the one given at the same element. The rule runs only
 * where there is one;</li>
 * <li><b>an {@code Optional} of it</b>: the one given at the same element, if
 * there is one;</li>
 * <li><b>a {@link Relation} of it</b>: every one given, at any element.</li>
 * </ul>
 * A component asking for a {@link Moment} names no rule, since none gives it.
 *
 * <p>
 * On the rule itself, it hands nothing over: the rule runs at an element only
 * where each rule it requires ran and didn't refuse, so one mistake is refused
 * once, by the rule it breaks first.
 *
 * <p>
 * No rule needs itself through what it requires, and a compile rule requires
 * only compile rules, by the rules beside it here, which every rule is under.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.RECORD_COMPONENT})
@Ruled(Require.WithoutCycle.class)
public @interface Require {

  /**
   * Returns the rules it needs: on a component, the one rule giving its fact.
   *
   * @return the rules
   */
  Class<? extends Rule<?>>[] value();

  /**
   * What a rule requires never leads back to it, so an ordinance can order the
   * rules.
   */
  record WithoutCycle() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      return cycle(type, type, List.of(type.display()), new HashSet<>())
          .map(path -> Reason.Declaration.of(WithoutCycle.class, type.display(),
              "%s requires itself through @Require: %s.", path)
              .withFix(new Fix.Help("Remove one of the requirements.")));
    }

    /**
     * Returns the rules a rule requires: on itself, and on each of its
     * components.
     *
     * @param rule the rule
     * @return the rules, each once, empty when it requires none
     */
    static List<Type> required(@NonNull Type rule) {
      return Stream.concat(named(rule), components(rule).flatMap(WithoutCycle::named)).distinct().toList();
    }

    /**
     * Returns the rules a rule requires at the same element, which are named
     * wherever it is: those on itself, and those giving a fact it can't run
     * without.
     *
     * @param rule the rule
     * @return the rules, each once, empty when it requires none
     */
    static List<Type> beside(@NonNull Type rule) {
      return Stream.concat(named(rule), components(rule)
          .filter(component -> !component.type().is(Optional.class) && !component.type().is(Relation.class))
          .flatMap(WithoutCycle::named))
          .distinct()
          .toList();
    }

    /**
     * Streams the rules {@code @Require} names on a rule or a component.
     *
     * @param element the rule or component
     * @return the rules, none when it carries no {@code @Require}
     */
    static Stream<Type> named(@NonNull Element element) {
      return element.annotation(Require.class).stream().flatMap(require -> require.types("value").stream());
    }

    /**
     * Streams a rule's components.
     *
     * @param rule the rule
     * @return the components, none when it isn't a record
     */
    private static Stream<Component> components(Type rule) {
      return rule instanceof Type.Record record ? record.components().stream() : Stream.of();
    }

    /**
     * Follows what a rule requires until it leads back to it.
     *
     * @param type the rule
     * @param from the rule reached so far
     * @param path the rules on the way, as they are shown
     * @param seen the rules followed, so none is twice
     * @return the rules on the way back, or empty when none leads back
     */
    private static Optional<String> cycle(Type type, Type from, List<String> path, Set<Type> seen) {
      for (Type required : required(from)) {
        List<String> through = Stream.concat(path.stream(), Stream.of(required.display())).toList();
        if (required.equals(type)) {
          return Optional.of(String.join(", ", through));
        }
        if (seen.add(required)) {
          Optional<String> found = cycle(type, required, through, seen);
          if (found.isPresent()) {
            return found;
          }
        }
      }
      return Optional.empty();
    }
  }

  /**
   * A compile rule requires only compile rules, since it runs where no runtime
   * rule does.
   */
  record CompileFirst() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type) || !type.is(Rule.Compile.class)) {
        return Optional.empty();
      }
      return WithoutCycle.required(type).stream()
          .filter(required -> required.is(Rule.Runtime.class))
          .findFirst()
          .map(required -> Reason.Declaration.of(CompileFirst.class, type.display(),
              "%s is a compile rule, but requires %s, a runtime rule.", required.display())
              .withFix(new Fix.Help("Make it a runtime rule, or require only compile rules.")));
    }
  }

  /**
   * Each component of a rule names the one rule giving what it takes, and
   * takes the fact that rule gives: as it is, as an {@code Optional}, or as a
   * {@link Relation}.
   */
  record TakesWhatIsGiven() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type.Record type)) {
        return Optional.empty();
      }
      return type.components().stream()
          .filter(component -> component.type().type().filter(asked -> asked.is(Moment.class)).isEmpty())
          .flatMap(component -> refusal(component).stream())
          .findFirst();
    }

    /**
     * Judges one component.
     *
     * @param component the component
     * @return the refusal, or empty when it takes what its rule gives
     */
    private static Optional<Reason.Declaration> refusal(Component component) {
      List<Type> sources = WithoutCycle.named(component).toList();
      if (sources.size() != 1) {
        return Optional.of(Reason.Declaration.of(TakesWhatIsGiven.class, component.display(), sources.isEmpty()
            ? "%s doesn't say which rule gives it."
            : "%s names several rules, but takes the fact one gives.")
            .withFix(new Fix.Help("""
                Name the one rule giving it, with @Require; what the code says itself is read from the element.""")));
      }
      Use taken = component.type();
      Optional<Type> fact = (taken.is(Optional.class) || taken.is(Relation.class)
          ? taken.arguments().stream().findFirst()
          : Optional.of(taken))
          .flatMap(Use::type);
      Optional<Type> given = given(sources.getFirst());
      return given.isPresent() && fact.equals(given)
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(TakesWhatIsGiven.class, component.display(),
              "%s takes %s from %s, which gives %s.", fact.map(Type::display).orElse(taken.qualified()),
              sources.getFirst().display(), given.map(Type::display).orElse("no fact"))
              .withFix(new Fix.Help("Take what it gives, an Optional of it, or a Relation of every one.")));
    }

    /**
     * Finds the fact a rule gives.
     *
     * @param rule the rule
     * @return the fact's type, or empty for a check, which gives none
     */
    private static Optional<Type> given(Type rule) {
      return rule.lineage().stream()
          .flatMap(each -> each.extended().stream())
          .filter(use -> use.is(Rule.Compile.class) || use.is(Rule.Runtime.class))
          .flatMap(use -> use.arguments().stream())
          .flatMap(use -> use.type().stream())
          .findFirst()
          .filter(fact -> !fact.isExactly(Refused.class));
    }
  }
}
