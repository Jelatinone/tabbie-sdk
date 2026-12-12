package cat.tabbie.sdk.metatabbie;

import java.util.Optional;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import lombok.NonNull;

/**
 * Settings a Cat may hold several of, each with its own folder, such as a
 * game's {@code World}. A patch is a registered interface extending this one.
 * It may declare parameters, records the code keeps, and shapes, which are
 * paths from its own folder. The Cat's own settings, the
 * {@link Parameter parameters} its distribution and its shapes declare, are
 * its Coat, which holds its patches.
 * <ul>
 * <li>A Cat holds a patch where one of its folder shapes reads it:
 * {@code Shaped.Folders.Of<World>} holds one per folder, each named by its
 * {@code {name}}, so each owns its files.</li>
 * <li>Which one the game uses is the game's own setting. A parameter typed
 * with a patch, or a {@code List} of it, refers to ones the Cat holds, and
 * is kept by their names.</li>
 * <li>A patch no shape reads is settings alone, such as one several Cats
 * share.</li>
 * </ul>
 *
 * <p>
 * A patch's parameters cascade: set on the Cat, a value holds for every one
 * the Cat holds, and set on one, it holds for that one. The player chooses
 * which shared Coats a Cat wears, and in what order, before its own; nothing
 * declares it. Core keeps the values, and renders each where its shape says.
 *
 * <p>
 * Being proxied, never instantiated, a patch is an interface, by its own rule
 * beside it here.
 */
@Ruled(Patch.IsInterface.class)
public interface Patch {

  /**
   * Returns the name the Cat knows this one by: its folder's name, for a
   * patch a folder shape reads. Core implements it.
   *
   * @return non-blank name
   */
  @NonNull
  String name();

  /**
   * Returns a shape as this one has it: one of its own, or one outside it
   * that is one per patch, by a placeholder naming this patch. Core
   * implements it.
   *
   * @param <Declared> the shape's type
   * @param shape      the shape's type
   * @return the shape
   */
  @NonNull
  <Declared> Declared at(@NonNull Class<Declared> shape);

  /**
   * A patch is an interface, never instantiated, since tabbie answers for
   * each one a Cat holds.
   *
   * @param type the declared type
   */
  record IsInterface(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.interfaced()
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(IsInterface.class, type.display(),
              "%s is a patch, so it is an interface, never instantiated.")
              .withFix(new Fix.Help("Make it an interface.")));
    }
  }
}
