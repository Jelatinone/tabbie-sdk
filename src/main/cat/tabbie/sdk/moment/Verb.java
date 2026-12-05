package cat.tabbie.sdk.moment;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.distribution.Resume;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.shape.Layout;
import lombok.NonNull;

/**
 * Marks an annotation as a verb: something a distribution does, such as
 * {@link cat.tabbie.sdk.distribution.Start @Start}, as the one default method
 * of the distribution carrying it. The rules read each verb's mark to check
 * its method, and the runner to call it when its moment comes. Only the SDK's
 * own annotations are verbs, since Tabbie runs only those.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.ANNOTATION_TYPE)
@Ruled(Verb.Check.class)
public @interface Verb {

  /**
   * Returns what the verb's method returns.
   *
   * @return the type, {@code void.class} for nothing
   */
  Class<?> returns() default void.class;

  /**
   * The rules of a verb: a distribution's verbs, one of each, with its hold
   * resumed; every argument one Tabbie hands over, from the verb's own scope;
   * and only the SDK's own annotations marked as verbs.
   */
  final class Check implements Rule {

    /**
     * Makes the rule, as {@link Rule} does, once, by this constructor.
     */
    public Check() {
    }

    @Override
    public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
      return Stream.concat(verbs(declaration), Hook.Check.imitated(declaration, Verb.class));
    }

    /**
     * A distribution's verbs, one of each, with its hold resumed, and every
     * argument one Tabbie hands over.
     *
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    private static Stream<Reason.Declaration> verbs(Declaration declaration) {
      Declaration.Type type = declaration.type();
      String name = type.display();
      boolean distribution = new Layout(declaration).kind().isEmpty() && type.is(Distribution.class);
      List<Reason.Declaration> refusals = new ArrayList<>();
      Map<String, List<String>> verbs = new LinkedHashMap<>();
      for (Declaration.Method method : type.methods()) {
        String at = String.format("%s.%s", name, method.name());
        for (Declaration.Type verb : method.marked(Verb.class)) {
          if (!distribution) {
            refusals.add(new Reason.Declaration.Displaced(at, verb.display(), "a distribution"));
            continue;
          }
          verbs.computeIfAbsent(verb.display(), _ -> new ArrayList<>()).add(method.name());
          Declaration.Values marks = verb.annotation(Verb.class).orElseThrow();
          String returns = marks.string("returns").orElse("void");
          if (!method.defaulted() || !method.returns().qualified().equals(returns)) {
            refusals.add(new Reason.Declaration.Unfit(at, verb.display(), String.format(
                "is a default method of the distribution returning %s", returns.equals("void")
                    ? "nothing"
                    : marks.types("returns").getFirst().display())));
          }
          refusals.addAll(Hook.Check.arguments(at, method, declaration));
        }
      }
      verbs.entrySet().stream()
          .filter(entry -> entry.getValue().size() > 1)
          .findFirst()
          .ifPresent(entry -> refusals.add(new Refusal.Rival(name, entry.getKey(), entry.getValue().get(0),
              entry.getValue().get(1))));
      if (distribution && verbs.containsKey("Hold") && !resumes(type)) {
        refusals.add(new Refusal.Unresumed(name));
      }
      return refusals.stream();
    }

    /**
     * Whether a type or one it extends declares a resume.
     *
     * @param type the type
     * @return true when one does
     */
    private static boolean resumes(Declaration.Type type) {
      return type.methods().stream().anyMatch(method -> method.has(Resume.class))
          || type.supertypes().stream().anyMatch(Check::resumes);
    }
  }

  /**
   * Why a declaration breaks these rules.
   */
  sealed interface Refusal extends Reason.Declaration {

    /**
     * One verb declared twice in one distribution, though a distribution has
     * one way each to start, stop, hold and resume.
     *
     * @param declaration the distribution
     * @param verb        the verb, without its {@code @}
     * @param first       the first method declaring it
     * @param second      the second method declaring it
     */
    record Rival(@NonNull String declaration, @NonNull String verb, @NonNull String first, @NonNull String second)
        implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s declares @%s twice, %s and %s. Keep one, and let an if inside it decide how.""", declaration, verb,
            first, second);
      }
    }

    /**
     * A distribution that holds its saving with nothing to resume it.
     *
     * @param declaration the distribution
     */
    record Unresumed(@NonNull String declaration) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s holds its saving with @Hold, but neither it nor what it extends declares @Resume. Add one that \
            resumes it.""", declaration);
      }
    }
  }

}
