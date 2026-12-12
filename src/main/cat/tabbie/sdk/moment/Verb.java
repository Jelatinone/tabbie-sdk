package cat.tabbie.sdk.moment;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Require;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import lombok.NonNull;

/**
 * Marks an annotation as a verb: something a distribution does, such as
 * {@link cat.tabbie.sdk.distribution.Start @Start}, as the one default method
 * of the distribution carrying it. The rules read each verb's mark to check
 * its method, and the runner to call it when its moment comes. Only the SDK's
 * own annotations are verbs, since Tabbie runs only those. Where a verb sits,
 * and how a distribution's verbs go together, are the distribution's own
 * rules, beside {@link Distribution}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.ANNOTATION_TYPE)
@Ruled({Distribution.VerbsOnDistribution.class, Verb.ReturnsWhatVerbNames.class, Hook.ArgumentsHandedOver.class,
    Hook.ReadsOwnShapesAndRecords.class, Hook.OnlySdkMoments.class})
public @interface Verb {

  /**
   * Returns what the verb's method returns.
   *
   * @return the type, {@code void.class} for nothing
   */
  Class<?> returns() default void.class;

  /**
   * A verb is a default method of the distribution returning what the verb
   * names.
   *
   * @param type   the declared type
   * @param method the verb's method
   */
  @Require(Distribution.VerbsOnDistribution.class)
  record ReturnsWhatVerbNames(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      for (Declaration.Type verb : method.marked(Verb.class)) {
        Declaration.Values marks = verb.annotation(Verb.class).orElseThrow();
        String returns = marks.string("returns").orElse("void");
        if (!type.calls(method) || !method.returns().qualified().equals(returns)) {
          return Optional.of(Reason.Declaration.unfit(ReturnsWhatVerbNames.class, type.display(method), verb.display(),
              String.format("is a default method of the distribution returning %s",
                  returns.equals("void") ? "nothing" : marks.types("returns").getFirst().display())));
        }
      }
      return Optional.empty();
    }
  }
}
