package cat.tabbie.sdk.shape;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import lombok.NonNull;

/**
 * Keeps a shape: with the Coat, or with its Collar inside a Collar. Tracking
 * is declared only, like {@code git add}: outside Collars nothing is kept
 * unless a shape says so, and everything beneath a tracked folder is kept too.
 * It is refused where it changes nothing.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled(Tracked.Check.class)
public @interface Tracked {

  /**
   * The rules of {@code @Tracked} and {@code @Untracked}: each only where it
   * changes something, and never both.
   */
  final class Check implements Rule {

    /**
     * Makes the rule, as {@link Rule} does, once, by this constructor.
     */
    public Check() {
    }

    @Override
    public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
      return tracking(declaration).stream();
    }

    /**
     * {@code @Tracked} and {@code @Untracked} only where they change something,
     * and never both.
     *
     * @param declaration the declaration
     * @return the refusal, or empty when it passes
     */
    private static Optional<Reason.Declaration> tracking(Declaration declaration) {
      Declaration.Type type = declaration.type();
      boolean tracked = type.has(Tracked.class);
      boolean untracked = type.has(Untracked.class);
      if (tracked && untracked) {
        return Optional.of(new Reason.Declaration.Torn(type.display(), "Tracked", "Untracked"));
      }
      if (!tracked && !untracked || declaration.metatabbie()) {
        return Optional.empty();
      }
      Layout.Kept around = new Layout(declaration).around();
      return Optional.of(around)
          .filter(kept -> kept.kept() == tracked)
          .map(kept -> new Reason.Declaration.Idle(type.display(), tracked ? "Tracked" : "Untracked", kept.why()));
    }
  }

}
