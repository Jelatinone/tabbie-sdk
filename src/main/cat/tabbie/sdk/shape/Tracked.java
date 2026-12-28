package cat.tabbie.sdk.shape;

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
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import lombok.NonNull;

/**
 * Keeps what it marks in the Coat's history: a shape with the Coat, or with
 * the patch whose folder it is inside. Tracking is declared only, like
 * {@code git add}: outside a patch no shape is kept unless it says so, and
 * everything beneath a tracked folder is kept too. It is about files: where a
 * {@link cat.tabbie.sdk.metatabbie.Document document} is kept is its place's to
 * say. It is refused where it changes nothing.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Kept.Finds.class, Tracked.AboutFiles.class, Tracked.NotAlsoUntracked.class,
    Tracked.ChangesSomething.class})
public @interface Tracked {

  /**
   * {@code @Tracked} and {@code @Untracked} say something about files: they sit
   * on a shape, or on a type with one in it.
   */
  record AboutFiles() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && !Shaped.Place.within(type)
          ? Outcome.refused(Reason.Declaration.redundant(AboutFiles.class, type.display(),
              type.has(Tracked.class) ? "Tracked" : "Untracked", "nothing within it is a shape"))
          : Outcome.holds();
    }
  }

  /**
   * A shape doesn't say both that it is tracked and that it isn't.
   */
  @Require(AboutFiles.class)
  record NotAlsoUntracked() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      return type.has(Tracked.class) && type.has(Untracked.class)
          ? Outcome.refused(Reason.Declaration.contradicting(NotAlsoUntracked.class, type.display(), "Tracked",
              "Untracked"))
          : Outcome.holds();
    }
  }

  /**
   * {@code @Tracked} or {@code @Untracked} changes something: what is around
   * the type, or what it extends, decides otherwise without it.
   *
   * @param unsaid whether each type is kept without either
   */
  @Require({NotAlsoUntracked.class, Kept.Finds.class})
  record ChangesSomething(@Require(Kept.Finds.class) @NonNull Relation<Kept> unsaid) implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      boolean tracked = element.has(Tracked.class);
      return Outcome.Verdict.of(unsaid.about(element)
          .filter(kept -> kept.kept() == tracked)
          .map(kept -> Reason.Declaration.redundant(ChangesSomething.class, element.display(),
              tracked ? "Tracked" : "Untracked", kept.why())));
    }
  }

}
