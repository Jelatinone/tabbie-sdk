package cat.tabbie.sdk.shape;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import lombok.NonNull;

/**
 * Keeps a shape: with the Coat, or with its layer inside a Coat kind's
 * folder. Tracking is declared only, like {@code git add}: outside a layer
 * nothing is kept unless a shape says so, and everything beneath a tracked
 * folder is kept too.
 * It is refused where it changes nothing.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Tracked.NotAlsoUntracked.class, Tracked.ChangesSomething.class})
public @interface Tracked {

  /**
   * A shape doesn't say both that it is tracked and that it isn't.
   *
   * @param type the declared type
   */
  record NotAlsoUntracked(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.has(Tracked.class) && type.has(Untracked.class)
          ? Optional.of(Reason.Declaration.contradicting(NotAlsoUntracked.class, type.display(), "Tracked",
              "Untracked"))
          : Optional.empty();
    }
  }

  /**
   * A shape says whether it is tracked only where that changes something: not
   * on a record Tabbie keeps, and not where what is around it decides the
   * same already.
   *
   * @param type     the declared type
   * @param layout   its layout
   * @param retained what it keeps
   */
  @Rule.After(NotAlsoUntracked.class)
  record ChangesSomething(@NonNull Declaration.Type type, @NonNull Layout layout, @NonNull Metatabbie.Retained retained)
      implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      boolean tracked = type.has(Tracked.class);
      if (!tracked && !type.has(Untracked.class) || retained.metatabbie()) {
        return Optional.empty();
      }
      return Optional.of(layout.kept())
          .filter(kept -> kept.kept() == tracked)
          .map(kept -> Reason.Declaration.redundant(ChangesSomething.class, type.display(),
              tracked ? "Tracked" : "Untracked",
              kept.why()));
    }
  }

}
