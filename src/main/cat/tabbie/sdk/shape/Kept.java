package cat.tabbie.sdk.shape;

import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Rule;
import lombok.NonNull;

/**
 * Whether what a type is, extends or is laid out inside keeps it with the
 * Coat, when it says nothing itself with {@link Tracked @Tracked} or
 * {@link Untracked @Untracked}.
 *
 * @param about the type
 * @param kept  whether it is kept
 * @param why   what decided it, as a clause
 */
public record Kept(@NonNull Type about, boolean kept, @NonNull String why) implements Fact {

  /**
   * Decides whether a type is kept when it says nothing: a record the code
   * keeps is; else the nearest type it extends that says decides; else the
   * nearest it is laid out inside; else it is kept only as part of each patch.
   *
   * @param type the type
   * @return whether it is kept, and what decided it
   */
  public static Kept of(@NonNull Type type) {
    if (type instanceof Type.Record && type.is(Metatabbie.class)) {
      return new Kept(type, true, "a record the code keeps is kept with the Coat");
    }
    Optional<Type> extended = type.lineage().stream().skip(1).filter(Kept::says).findFirst();
    if (extended.isPresent()) {
      return said(type, "it extends", extended.get());
    }
    Optional<Type> around = Located.inside(type,
        each -> Perpatch.patch(each) || Perpatch.named(each).isPresent() || says(each));
    if (around.isPresent()) {
      String display = around.get().display();
      if (Perpatch.patch(around.get())) {
        return new Kept(type, true, String.format("it's inside %s, which is a patch", display));
      }
      return Perpatch.named(around.get()).isPresent()
          ? new Kept(type, true, String.format("it's inside %s, which is one per patch", display))
          : said(type, "it's inside", around.get());
    }
    return Perpatch.named(type).isPresent() || Perpatch.redefined(type) || Perpatch.each(type)
        ? new Kept(type, true, "it's part of each patch")
        : new Kept(type, false, "nothing around it is kept");
  }

  /**
   * Whether a type says itself whether it is kept.
   *
   * @param type the type
   * @return true when it does
   */
  private static boolean says(Type type) {
    return type.has(Tracked.class) || type.has(Untracked.class);
  }

  /**
   * Takes what another type says.
   *
   * @param type  the type
   * @param how   how it stands to the other, as the clause begins
   * @param other the type saying
   * @return whether it is kept, as the other is
   */
  private static Kept said(Type type, String how, Type other) {
    boolean tracked = other.has(Tracked.class);
    return new Kept(type, tracked, String.format("%s %s, which is %s", how, other.display(),
        tracked ? "tracked" : "untracked"));
  }

  /**
   * Gives whether each type is kept when it says nothing.
   */
  public record Finds() implements Rule.Compile<Kept> {

    @Override
    public Outcome<Kept> process(@NonNull Element element) {
      return element instanceof Type type ? Outcome.of(Kept.of(type)) : Outcome.holds();
    }
  }
}
