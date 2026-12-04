package cat.tabbie.sdk.metatabbie;

import lombok.NonNull;

/**
 * A save: what a distribution is to a Cat, a Collar is to each save. A kind
 * of save is an interface extending it, such as a game's {@code World},
 * registered by its identifier as a distribution is, such as
 * {@code minecraft-java:world}, so its parameters are kept on each Collar
 * under it.
 * Shapes nested in it are paths from the save's folder, wherever the Cat
 * keeps it, and everything inside it is one per Collar. A distribution lays
 * out where its saves go with a shape such as
 * {@code Shaped.Folders.Of<@Collared World>}, and wears them with a
 * {@link Coat.Outfit}. A Collar is a {@link Coat} that also holds a save, so
 * records declared in it are kept with each Collar.
 */
public interface Collar extends Coat {

  /**
   * Returns the name the Cat knows this Collar by. The runner implements it.
   *
   * @return non-blank name
   */
  @NonNull
  String name();

  /**
   * Returns a shape as this Collar has it: one of its own, or a shape outside
   * it that is one per Collar, by this Collar's name. The runner implements
   * it.
   *
   * @param <Declared> the shape's type
   * @param shape      the shape's type
   * @return the shape
   */
  @NonNull
  <Declared> Declared at(@NonNull Class<Declared> shape);
}
