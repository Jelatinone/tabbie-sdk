package cat.tabbie.sdk.shape;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import lombok.NonNull;

/**
 * Keeps what it marks in the Coat's history: a shape with the Coat, or with
 * the patch whose folder it is inside. Tracking is declared only, like
 * {@code git add}: outside a patch no shape is kept unless it says so, and
 * everything beneath a tracked folder is kept too. A record the code keeps is
 * kept already, unless {@link Untracked @Untracked}. It is refused where it
 * changes nothing.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Tracked.NotAlsoUntracked.class, Tracked.ChangesSomething.class})
public @interface Tracked {

  /**
   * A shape doesn't say both that it is tracked and that it isn't.
   */
  record NotAlsoUntracked() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      return type.has(Tracked.class) && type.has(Untracked.class)
          ? Optional.of(Reason.Declaration.contradicting(NotAlsoUntracked.class, type.display(), "Tracked",
              "Untracked"))
          : Optional.empty();
    }
  }

  /**
   * A declaration says whether it is tracked only where that changes
   * something: not where it would be kept or left out the same without
   * saying, as a record the code keeps is kept, and a shape is as what is
   * around it decides.
   */
  @Require(NotAlsoUntracked.class)
  record ChangesSomething()
      implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      Metatabbie.Retained retained = Metatabbie.Retained.of(type);
      boolean tracked = type.has(Tracked.class);
      if (!tracked && !type.has(Untracked.class)) {
        return Optional.empty();
      }
      Layout.Kept unsaid = retained.metatabbie()
          ? new Layout.Kept(true, "a record the code keeps is kept with the Coat")
          : layout.kept();
      return Optional.of(unsaid)
          .filter(kept -> kept.kept() == tracked)
          .map(kept -> Reason.Declaration.redundant(ChangesSomething.class, type.display(),
              tracked ? "Tracked" : "Untracked",
              kept.why()));
    }
  }

}
