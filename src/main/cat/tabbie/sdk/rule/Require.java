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
 * Makes a rule require others at the same element. On the rule, it runs at
 * an element only where each of them ran and didn't refuse. On one of its
 * components, the rule reads what they declared there: one rule's part, when
 * the rule runs only where there is one; an {@code Optional} of it; a
 * {@code List} of the parts several rules declare; or the whole
 * {@link Outcome}. A rule reading a rule that didn't run there doesn't run
 * either. The rules it requires run before it, and whatever names a rule
 * names them too, so they run where it does. No rule requires itself through
 * the rules it requires, and a compile rule requires only compile rules, by
 * the rules beside it here, which every rule is under.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.RECORD_COMPONENT})
@Ruled(Require.WithoutCycle.class)
public @interface Require {

  /**
   * Returns the rules it requires.
   *
   * @return the rules
   */
  Class<? extends Rule<?>>[] value();

  /**
   * What a rule requires never leads back to it, so the walk can order it.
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
    static List<Type> required(Type rule) {
      Stream<Component> components = rule instanceof Type.Record record ? record.components().stream() : Stream.of();
      return Stream.concat(rule.annotation(Require.class).stream(), components
          .flatMap(component -> component.annotation(Require.class).stream()))
          .flatMap(require -> require.types("value").stream())
          .distinct()
          .toList();
    }

    /**
     * Follows what a rule requires, depth first, looking for the way back to
     * the rule this checks.
     *
     * @param type the rule checked
     * @param from the rule followed from
     * @param path the rules followed so far, the checked one first
     * @param seen the rules already followed, so none is twice
     * @return the way back, as the rules' names, or empty when there is none
     */
    private static Optional<String> cycle(Type type, Type from, List<String> path, Set<String> seen) {
      for (Type required : required(from)) {
        List<String> through = Stream.concat(path.stream(), Stream.of(required.display())).toList();
        if (required.qualified().equals(type.qualified())) {
          return Optional.of(String.join(", ", through));
        }
        if (seen.add(required.qualified())) {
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
   * A compile rule requires only compile rules: a runtime rule's part doesn't
   * exist while compiling.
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
   * A component reading other rules' parts has the type those parts are: the
   * part, an {@code Optional} or the {@link Outcome} of it from one rule, or a
   * {@code List} of them from several.
   */
  record PartMatches() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type.Record type)) {
        return Optional.empty();
      }
      return type.components().stream()
          .flatMap(component -> refusal(type, component).stream())
          .findFirst();
    }

    /**
     * Judges one of a rule's components.
     *
     * @param type      the rule
     * @param component one of what it asks for
     * @return the refusal, or empty when it reads no part or reads it so
     */
    private static Optional<Reason.Declaration> refusal(Type type, Component component) {
      List<Type> rules = component.annotation(Require.class).stream()
          .flatMap(require -> require.types("value").stream())
          .toList();
      if (rules.isEmpty()) {
        return Optional.empty();
      }
      Use asked = component.type();
      List<String> parts = rules.stream().map(PartMatches::part).distinct().toList();
      boolean wrapped = asked.arguments().size() == 1
          && parts.equals(List.of(asked.arguments().getFirst().qualified()));
      boolean fits = rules.size() == 1
          ? parts.contains(asked.qualified()) || wrapped && (asked.is(Optional.class) || asked.is(Outcome.class))
          : wrapped && asked.is(List.class);
      return fits
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(PartMatches.class, type.display(component),
              "%s reads the part of %s, which is %s, as a %s.",
              String.join(" and ", rules.stream().map(Type::display).toList()),
              String.join(" or ", parts.stream().map(PartMatches::simple).toList()), simple(asked.qualified()))
              .withFix(new Fix.Help("""
                  Read one rule's part as it is, or as an Optional or Outcome of it, and several rules' parts as a \
                  List of what they declare.""")));
    }

    /**
     * Names a type by its simple name, as a refusal shows it.
     *
     * @param qualified the type's canonical name
     * @return the name after the last dot
     */
    private static String simple(String qualified) {
      return qualified.substring(qualified.lastIndexOf('.') + 1);
    }

    /**
     * Returns what a rule declares: the part its kind names, {@code Void} for
     * a rule that only judges.
     *
     * @param rule the rule
     * @return the part's canonical name
     */
    private static String part(Type rule) {
      return rule.lineage().stream()
          .flatMap(each -> each.extended().stream())
          .filter(use -> use.is(Rule.Compile.class) || use.is(Rule.Runtime.class))
          .filter(use -> use.arguments().size() == 1)
          .map(use -> use.arguments().getFirst().qualified())
          .findFirst()
          .orElse(Void.class.getCanonicalName());
    }
  }
}
