package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Annotation;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.shape.Collared;
import cat.tabbie.sdk.shape.Untracked;
import lombok.NonNull;

/**
 * A record Tabbie keeps for the code that writes it, rather than a value
 * users set, which is a {@link Parameter}. Its key is its owner's registered
 * identifier, a slash, and its own simple name in kebab case, such as
 * {@code acme:base/license-accepted}: its owner is the outermost
 * registered type around it, whose scope it shares. Where it is kept follows
 * from where it is declared: in a distribution, on the Coat; in a Collar kind,
 * or marked {@link cat.tabbie.sdk.shape.Collared @Collared}, on each Collar;
 * marked {@link cat.tabbie.sdk.shape.Untracked @Untracked}, aside in the Bed;
 * and marked {@link Home @Home}, in Home, once for every Cat. Code reads and
 * writes one through a {@link Document}.
 */
@Ruled(Metatabbie.Check.class)
public interface Metatabbie {

  /**
   * The handle a moment reads and writes a record the code keeps through, as an
   * argument such as {@code Metatabbie.Document<LicenseAccepted> accepted}. A
   * moment that only reads one takes it as an {@code Optional} instead. What it
   * puts is kept only when the whole moment succeeds.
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

  /**
   * The rules of a record Tabbie keeps: it has a key, and {@code @Home} sits
   * only on one, never beside {@code @Collared} or {@code @Untracked}. It is
   * under {@link Metatabbie} and {@code @Home}.
   */
  final class Check implements Rule {

    /**
     * Makes the rule, as {@link Rule} does, once, by this constructor.
     */
    public Check() {
    }

    @Override
    public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
      return Stream.concat(records(declaration), homes(declaration));
    }

    /**
     * A record Tabbie keeps has a key.
     *
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    private static Stream<Reason.Declaration> records(Declaration declaration) {
      return declaration.metatabbie() && declaration.key().isEmpty()
          ? Stream.of(new Reason.Declaration.Ownerless(declaration.type().display()))
          : Stream.empty();
    }

    /**
     * {@code @Home} only on a record the code keeps, and never beside
     * {@code @Collared} or {@code @Untracked}.
     *
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    private static Stream<Reason.Declaration> homes(Declaration declaration) {
      Declaration.Type type = declaration.type();
      if (!type.has(Home.class)) {
        return Stream.empty();
      }
      if (!declaration.metatabbie()) {
        return Stream.of(new Reason.Declaration.Displaced(type.display(), "Home", "a record the code keeps"));
      }
      return Stream.<Class<? extends Annotation>>of(Collared.class, Untracked.class)
          .filter(type::has)
          .<Reason.Declaration>map(other -> new Reason.Declaration.Torn(type.display(), "Home",
              other.getSimpleName()))
          .limit(1);
    }
  }

}
