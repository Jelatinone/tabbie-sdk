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
import java.util.Optional;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.distribution.Hold;
import cat.tabbie.sdk.distribution.Resume;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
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
@Ruled({Verb.OnDistribution.class, Verb.ReturnsWhatVerbNames.class, Hook.ArgumentsHandedOver.class,
    Hook.ReadsOwnShapesAndRecords.class, Verb.OncePerDistribution.class, Verb.HoldPairsWithResume.class,
    Hook.OnlySdkMoments.class})
public @interface Verb {

  /**
   * Returns what the verb's method returns.
   *
   * @return the type, {@code void.class} for nothing
   */
  Class<?> returns() default void.class;

  /**
   * A verb sits on a distribution.
   *
   * @param type   the declared type
   * @param method the verb's method
   * @param layout the type's layout
   */
  record OnDistribution(@NonNull Declaration.Type type, @NonNull Declaration.Method method, @NonNull Layout layout)
      implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean distribution = layout.kind().isEmpty() && type.is(Distribution.class);
      return method.marked(Verb.class).stream()
          .filter(verb -> !distribution)
          .findFirst()
          .map(verb -> Reason.Declaration.displaced(OnDistribution.class, type.display(method), verb.display(),
              "a distribution"));
    }
  }

  /**
   * A verb is a default method of the distribution returning what the verb
   * names.
   *
   * @param type   the declared type
   * @param method the verb's method
   */
  @Rule.After(OnDistribution.class)
  record ReturnsWhatVerbNames(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      for (Declaration.Type verb : method.marked(Verb.class)) {
        Declaration.Values marks = verb.annotation(Verb.class).orElseThrow();
        String returns = marks.string("returns").orElse("void");
        if (!method.defaulted() || !method.returns().qualified().equals(returns)) {
          return Optional.of(Reason.Declaration.unfit(ReturnsWhatVerbNames.class, type.display(method), verb.display(),
              String.format("is a default method of the distribution returning %s",
                  returns.equals("void") ? "nothing" : marks.types("returns").getFirst().display())));
        }
      }
      return Optional.empty();
    }
  }

  /**
   * A distribution declares each verb once.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record OncePerDistribution(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      if (!layout.kind().isEmpty() || !type.is(Distribution.class)) {
        return Optional.empty();
      }
      Map<String, List<String>> verbs = new LinkedHashMap<>();
      type.methods().forEach(method -> method.marked(Verb.class)
          .forEach(verb -> verbs.computeIfAbsent(verb.display(), _ -> new ArrayList<>()).add(method.name())));
      return verbs.entrySet().stream()
          .filter(entry -> entry.getValue().size() > 1)
          .findFirst()
          .map(entry -> Reason.Declaration.of(OncePerDistribution.class, type.display(),
              "%s declares @%s twice, %s and %s.",
              entry.getKey(), entry.getValue().get(0), entry.getValue().get(1))
              .withFix(new Fix.Help("Keep one, and let an if inside it decide how.")));
    }
  }

  /**
   * A distribution holding its saving with {@code @Hold} resumes it with
   * {@code @Resume}, itself or through what it extends.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record HoldPairsWithResume(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean holds = type.methods().stream().anyMatch(method -> method.has(Hold.class));
      return layout.kind().isEmpty() && type.is(Distribution.class) && holds && !resumes(type)
          ? Optional.of(Reason.Declaration.of(HoldPairsWithResume.class, type.display(),
              "%s holds its saving with @Hold, but neither it nor what it extends declares @Resume.")
              .withFix(new Fix.Help("Add one that resumes it.")))
          : Optional.empty();
    }

    /**
     * Whether a type, or a type it extends, declares {@code @Resume}.
     *
     * @param type the type
     * @return true when one does
     */
    private static boolean resumes(Declaration.Type type) {
      return type.lineage().stream().anyMatch(each -> each.methods().stream().anyMatch(method -> method.has(
          Resume.class)));
    }
  }

}
