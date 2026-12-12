package cat.tabbie.sdk.registry;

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

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import lombok.NonNull;

/**
 * Makes a rule require others at its place: it runs there only once each of
 * them passed there, or at the wider place it lies in, such as the type
 * around a method. The rules it requires run before it. A rule without it
 * always runs. No rule may require itself, through the rules it requires, by
 * its own rule beside it here.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled(Require.WithoutCycle.class)
public @interface Require {

  /**
   * Returns the rules it requires.
   *
   * @return the rules
   */
  Class<? extends Rule>[] value();

  /**
   * What a rule requires never leads back to it, so the walk can order it.
   *
   * @param type the declared type
   */
  record WithoutCycle(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return cycle(type, List.of(type.display()), new HashSet<>())
          .map(path -> Reason.Declaration.of(WithoutCycle.class, type.display(),
              "%s requires itself through @Require: %s.", path)
              .withFix(new Fix.Help("Remove one of the requirements.")));
    }

    /**
     * Follows what a rule requires, depth first, looking for the way back to
     * the rule this checks.
     *
     * @param from the rule followed from
     * @param path the rules followed so far, the checked one first
     * @param seen the rules already followed, so none is twice
     * @return the way back, as the rules' names, or empty when there is none
     */
    private Optional<String> cycle(Declaration.Type from, List<String> path, Set<String> seen) {
      for (Declaration.Type required : from.annotation(Require.class).stream()
          .flatMap(require -> require.types("value").stream())
          .toList()) {
        List<String> through = Stream.concat(path.stream(), Stream.of(required.display())).toList();
        if (required.qualified().equals(type.qualified())) {
          return Optional.of(String.join(", ", through));
        }
        if (seen.add(required.qualified())) {
          Optional<String> found = cycle(required, through, seen);
          if (found.isPresent()) {
            return found;
          }
        }
      }
      return Optional.empty();
    }
  }
}
