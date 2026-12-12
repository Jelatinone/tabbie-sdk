package cat.tabbie.sdk.metatabbie;

import java.util.Optional;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import lombok.NonNull;

/**
 * What a Cat wears that carries settings. The root Coat is a distribution's
 * own: the {@link Parameter parameters} it and its shapes declare.
 *
 * <p>
 * A Coat kind is a registered interface extending this one, such as a
 * game's {@code World}. It may declare parameters, records the code keeps,
 * and shapes, which are paths from its own folder.
 * <ul>
 * <li>A Cat holds layers of a kind where one of its folder shapes reads the
 * kind: {@code Shaped.Folders.Of<World>} holds one per folder, each named by
 * its {@code {name}}, so each layer owns its files.</li>
 * <li>Which layer the game uses is the game's own setting. A parameter typed
 * with the kind, or a {@code List} of it, refers to layers the Cat holds, and
 * is kept by their names.</li>
 * <li>A kind no shape reads is settings alone, such as one several Cats
 * share.</li>
 * </ul>
 *
 * <p>
 * A kind's parameters cascade: set on the Cat, a value holds for every layer
 * of the kind, and set on one layer, it holds for that one. The player
 * chooses which shared Coats a Cat wears, and in what order, before its own;
 * nothing declares it. Core keeps the values, and renders each where its
 * shape says.
 *
 * <p>
 * Being proxied, never instantiated, a Coat kind is an interface, by its own
 * rule beside it here.
 */
@Ruled(Coat.IsInterface.class)
public interface Coat {

  /**
   * Returns the name the Cat knows this layer by: its folder's name, for a
   * kind a folder shape reads. Core implements it.
   *
   * @return non-blank name
   */
  @NonNull
  String name();

  /**
   * Returns a shape as this layer has it: one of its own, or one outside it
   * that is one per layer, by a placeholder naming this kind. Core
   * implements it.
   *
   * @param <Declared> the shape's type
   * @param shape      the shape's type
   * @return the shape
   */
  @NonNull
  <Declared> Declared at(@NonNull Class<Declared> shape);

  /**
   * A Coat kind is an interface, never instantiated, since tabbie answers for
   * each of its layers.
   *
   * @param type the declared type
   */
  record IsInterface(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.interfaced()
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(IsInterface.class, type.display(),
              "%s is a Coat kind, so it is an interface, never instantiated.")
              .withFix(new Fix.Help("Make it an interface.")));
    }
  }
}
