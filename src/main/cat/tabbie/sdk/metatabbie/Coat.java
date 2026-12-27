package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import lombok.NonNull;

/**
 * Keeps a {@link Document} declared in a {@link Patch patch} once, on the Cat's
 * own Coat, rather than on each one the Cat holds. Anywhere else a document is
 * on the Coat already, so it is refused.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Document.Placed.class, Document.OnePlace.class, Coat.ChangesSomething.class})
public @interface Coat {

  /**
   * {@code @Coat} changes something: without it, the document would be kept on
   * each one of a patch.
   */
  @Require(Document.OnePlace.class)
  record ChangesSomething() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && Document.Retained.patch(type).isEmpty()
          ? Outcome.refused(Reason.Declaration.redundant(ChangesSomething.class, type.display(), "Coat",
              "it's kept on the Coat already"))
          : Outcome.holds();
    }
  }
}
