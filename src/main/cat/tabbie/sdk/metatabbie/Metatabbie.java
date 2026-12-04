package cat.tabbie.sdk.metatabbie;

import java.util.Optional;

import lombok.NonNull;

/**
 * A record Tabbie keeps for the code that writes it, rather than a value
 * users set, which is a {@link Parameter}. Its key is its owner's registered
 * identifier, a slash, and its own simple name in kebab case, such as
 * {@code minecraft-java:base/eula-accepted}: its owner is the outermost
 * registered type around it, whose scope it shares. Where it is kept follows
 * from where it is declared: in a distribution, on the Coat; in a Collar kind,
 * or marked {@link cat.tabbie.sdk.shape.Collared @Collared}, on each Collar;
 * marked {@link cat.tabbie.sdk.shape.Untracked @Untracked}, aside in the Bed;
 * and marked {@link Home @Home}, in Home, once for every Cat. Code reads and
 * writes one through a {@link Document}.
 */
public interface Metatabbie {

  /**
   * The handle a moment reads and writes a record the code keeps through, as
   * an argument such as {@code Metatabbie.Document<EulaAccepted> accepted}. A
   * moment that only reads one takes it as an {@code Optional} instead. What
   * it puts is kept only when the whole moment succeeds.
   *
   * @param <Kept> the record
   */
  interface Document<Kept extends Metatabbie> {

    /**
     * Returns the record as kept, with what this moment put.
     *
     * @return the record, or empty when none is kept yet
     */
    @NonNull
    Optional<Kept> get();

    /**
     * Keeps a record, replacing the one kept before.
     *
     * @param kept the record
     */
    void put(@NonNull Kept kept);
  }
}
