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
 * Names the {@link Rule rules} of the annotation or type it sits on, in the
 * order they run. An annotation's rules run at each element it is written
 * on, and at each element carrying it on an annotation written there, as
 * {@code @Hook}'s run at each method marked with a hook's moment; a type's
 * rules run at the type and at every type extending it: the rules on
 * {@code @Command} check every command, and those on a type every type
 * extending it.
 *
 * <p>
 * A value may name another annotation or type carrying {@code @Ruled}
 * instead of a rule: its rules are inherited, added where it is named, as
 * the kinds of shape inherit {@code @Shaped}'s with
 * {@code @Ruled(Shaped.class)}. One list may name rules and inherit others.
 * It names every rule each of its rules requires, so a rule runs wherever
 * what it requires does.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.ANNOTATION_TYPE, ElementType.TYPE})
@Ruled(Ruled.NamesRequired.class)
public @interface Ruled {

  /**
   * Returns the rules, in the order they run, and what it inherits rules
   * from.
   *
   * @return each rule's record, or an annotation or type carrying
   *         {@code @Ruled} whose rules it inherits
   */
  Class<?>[] value();

  /**
   * An annotation or type naming a rule names every rule it requires, itself
   * or through what it inherits rules from: a rule reads what it requires at
   * the same element, so they run at the same elements.
   */
  record NamesRequired() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Set<String> named = new LinkedHashSet<>();
      Set<Type> rules = new LinkedHashSet<>();
      named(type, rules, named);
      Set<String> names = new LinkedHashSet<>();
      rules.forEach(rule -> names.add(rule.qualified()));
      for (Type rule : rules) {
        Optional<Type> missing = Require.WithoutCycle.required(rule).stream()
            .filter(required -> !names.contains(required.qualified()))
            .findFirst();
        if (missing.isPresent()) {
          return Optional.of(Reason.Declaration.of(NamesRequired.class, type.display(),
              "%s names %s, which requires %s, but doesn't name it.", rule.display(), missing.get().display())
              .withFix(new Fix.Help(String.format("Name %s too.", missing.get().display()))));
        }
      }
      return Optional.empty();
    }

    /**
     * Gathers the rules an annotation or type names, and those it inherits.
     *
     * @param naming the annotation or type
     * @param rules  the rules found so far, which this adds to
     * @param seen   the annotations and types followed, so none is twice
     */
    private static void named(Type naming, Set<Type> rules, Set<String> seen) {
      if (!seen.add(naming.qualified())) {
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
