package cat.tabbie.sdk.moment;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.AccessFlag;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Values;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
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
@Ruled({Distribution.VerbsOnDistribution.class, Verb.ReturnsWhatVerbNames.class, Verb.ArgumentsHandedOver.class,
    Verb.ReadsOwnShapesAndDocuments.class, Hook.OnlySdkMoments.class})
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
   */
  @Require(Distribution.VerbsOnDistribution.class)
  record ReturnsWhatVerbNames() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      for (Type verb : method.marked(Verb.class)) {
        Values marks = verb.annotation(Verb.class).orElseThrow();
        String returns = marks.string("returns").orElse("void");
        // Tabbie calls a record's public instance method, and an interface's default method
        boolean called = type instanceof Type.Record
            ? method.flags().contains(AccessFlag.PUBLIC) && !method.flags().contains(AccessFlag.STATIC)
            : method.defaulted();
        if (!called || !method.returns().qualified().equals(returns)) {
          return Optional.of(Reason.Declaration.unfit(ReturnsWhatVerbNames.class, type.display(method), verb.display(),
              String.format("is a default method of the distribution returning %s",
                  returns.equals("void") ? "nothing" : marks.types("returns").getFirst().display())));
        }
      }
      return Optional.empty();
    }
  }

  /**
   * Each argument of a verb is one Tabbie hands over, as a hook's is, by
   * {@link Hook.ArgumentsHandedOver}.
   */
  @Require(Distribution.VerbsOnDistribution.class)
  record ArgumentsHandedOver() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Method method
          ? Hook.ArgumentsHandedOver.judged(ArgumentsHandedOver.class, method)
          : Optional.empty();
    }
  }

  /**
   * A verb reads only its own type's shapes and documents, and those of what
   * it extends, as a hook does, by {@link Hook.ReadsOwnShapesAndDocuments}.
   */
  @Require(ArgumentsHandedOver.class)
  record ReadsOwnShapesAndDocuments() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Method method
          ? Hook.ReadsOwnShapesAndDocuments.judged(ReadsOwnShapesAndDocuments.class, method)
          : Optional.empty();
    }
  }
}
