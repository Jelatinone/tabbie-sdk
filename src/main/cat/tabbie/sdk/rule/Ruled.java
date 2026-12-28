package cat.tabbie.sdk.rule;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import lombok.NonNull;

/**
 * Says whose {@link Rule rules} run where it sits: on an annotation or a type,
 * those it names, in the order they run; on a type variable, those of the
 * type given in its place.
 *
 * <p>
 * An annotation's rules run at each element it is written on, and at each
 * element carrying it on an annotation written there; a type's rules run at
 * the type and at every type extending it: the rules on {@code @Install}
 * check every shape installing files, and those on {@code Command} every
 * command.
 *
 * <p>
 * A value may name another annotation or type carrying {@code @Ruled}
 * instead of a rule: its rules are inherited, added where it is named, as
 * the kinds of shape inherit {@code @Shaped}'s with
 * {@code @Ruled(Shaped.class)}. One list may name rules and inherit others.
 * It names every rule each of its rules requires at the same element, so a
 * rule runs wherever those do.
 *
 * <p>
 * On a type variable, it names nothing: the type given there is named in its
 * place, once a type extending this one gives it. So
 * {@code Moment<@Ruled Called extends Call>} runs {@code Start}'s rules at
 * every type extending {@code Moment<Start>}, about that type; a type passing
 * the variable on, as a generic one does, gets them once a type extending it
 * gives one. That is the one difference by where it sits: on an annotation or
 * a type, it names something, and on a type variable, nothing, as the rules
 * beside it here say.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.ANNOTATION_TYPE, ElementType.TYPE, ElementType.TYPE_PARAMETER})
@Ruled({Ruled.NamesRequired.class, Ruled.NamesSomething.class, Ruled.VariableNamesNothing.class})
public @interface Ruled {

  /**
   * Returns the rules, in the order they run, and what it inherits rules
   * from.
   *
   * @return each rule's record, or an annotation or type carrying
   *         {@code @Ruled} whose rules it inherits; nothing on a type
   *         variable
   */
  Class<?>[] value() default {};

  /**
   * On an annotation or a type, it names something: a rule, or an annotation
   * or type whose rules it inherits.
   */
  record NamesSomething() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(element.annotation(Ruled.class)
          .filter(ruled -> ruled.types("value").isEmpty())
          .map(ruled -> Reason.Declaration.of(NamesSomething.class, element.display(),
              "%s carries @Ruled, but names no rule.")
              .withFix(new Fix.Help("Name its rules, or remove @Ruled."))));
    }
  }

  /**
   * On a type variable, it names nothing, since the type given there brings
   * its own rules. Rules for every type giving it belong on the type
   * declaring the variable, which those types extend.
   */
  record VariableNamesNothing() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type
          ? Outcome.Verdict.of(type.variables().stream()
              .filter(variable -> variable.annotation(Ruled.class)
                  .filter(ruled -> !ruled.types("value").isEmpty())
                  .isPresent())
              .findFirst()
              .map(variable -> Reason.Declaration.of(VariableNamesNothing.class, variable.display(),
                  "%s names rules with @Ruled, but a type variable names none: what is given brings its own.")
                  .withFix(new Fix.Help(String.format("Name them on %s instead.", type.display())))))
          : Outcome.holds();
    }
  }

  /**
   * An annotation or type naming a rule names every rule it requires on its
   * type, itself or through what it inherits rules from, so they run at the
   * same elements. A rule it only takes facts from, naming it on a component
   * alone, runs wherever that one is named.
   */
  record NamesRequired() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      Set<Type> rules = new LinkedHashSet<>();
      named(type, rules, new LinkedHashSet<>());
      for (Type rule : rules) {
        Optional<Type> missing = Require.Required.by(rule).first().stream()
            .filter(required -> !rules.contains(required))
            .findFirst();
        if (missing.isPresent()) {
          return Outcome.refused(Reason.Declaration.of(NamesRequired.class, type.display(),
              "%s names %s, which requires %s, but doesn't name it.", rule.display(), missing.get().display())
              .withFix(new Fix.Help(String.format("Name %s too.", missing.get().display()))));
        }
      }
      return Outcome.holds();
    }

    /**
     * Gathers the rules an annotation or type names, and those it inherits.
     *
     * @param naming the annotation or type
     * @param rules  the rules found so far, which this adds to
     * @param seen   the annotations and types followed, so none is twice
     */
    private static void named(Type naming, Set<Type> rules, Set<Type> seen) {
      if (!seen.add(naming)) {
        return;
      }
      naming.annotation(Ruled.class).stream()
          .flatMap(ruled -> ruled.types("value").stream())
          .forEach(each -> {
            if (each.is(Rule.class)) {
              rules.add(each);
            } else {
              named(each, rules, seen);
            }
          });
    }
  }
}
