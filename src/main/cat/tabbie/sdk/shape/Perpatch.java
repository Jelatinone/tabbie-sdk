package cat.tabbie.sdk.shape;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.metatabbie.Patch;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Rule;
import lombok.NonNull;

/**
 * The {@link Patch patch} a shape is one per, and how. A shape that is the
 * Cat's alone has none.
 *
 * @param about  the shape
 * @param patch  the patch
 * @param how    how it is one per patch
 * @param inside the nearest type it is laid out inside that is per patch
 *               already: a patch, or else a shape one per patch
 */
public record Perpatch(@NonNull Type about, @NonNull Type patch, @NonNull How how, @NonNull Optional<Type> inside)
    implements Fact {

  /**
   * How a shape is one per patch.
   */
  public enum How {

    /**
     * A patch's placeholder in one node's path, such as
     * <code>{world}_nether</code>: one node per patch.
     */
    NODE,

    /**
     * A patch's placeholder in a list's path: one whole list per patch.
     */
    LIST,

    /**
     * {@code Of<K>}, a patch {@code K}: each node it holds is one of
     * {@code K}, named by its {@value Shaped#NAME}.
     */
    EACH,

    /**
     * Inside a patch or a shape one per patch, or redefining such a part:
     * part of each patch as it is.
     */
    PART
  }

  /**
   * Works out how a shape is one per patch.
   *
   * @param type the shape
   * @return the patch and how, or empty when it is the Cat's, or its
   *         placeholder names no one patch its owner holds
   */
  public static Optional<Perpatch> of(@NonNull Type type) {
    Optional<Type> inside = Located.inside(type, Perpatch::patch)
        .or(() -> Located.inside(type, each -> named(each).isPresent() || each(each)));
    Optional<String> named = named(type);
    if (named.isPresent()) {
      List<Type> patches = held(type).stream()
          .filter(each -> placeholder(each).equals(named.get()))
          .toList();
      How how = type.is(Shaped.Files.class) || type.is(Shaped.Folders.class) ? How.LIST : How.NODE;
      return patches.size() == 1 ? Optional.of(new Perpatch(type, patches.getFirst(), how, inside)) : Optional.empty();
    }
    if (each(type)) {
      return Interpreted.of(type).map(read -> new Perpatch(type, read.as(), How.EACH, inside));
    }
    return inside.flatMap(Perpatch::holding)
        .or(() -> Redefined.of(type).stream()
            .flatMap(redefined -> redefined.shapes().stream())
            .filter(Perpatch::part)
            .flatMap(shape -> of(shape).stream())
            .map(Perpatch::patch)
            .findFirst())
        .map(patch -> new Perpatch(type, patch, How.PART, inside));
  }

  /**
   * Returns the patch something per patch is for: itself, when it is a patch.
   *
   * @param type the patch, or the shape one per patch
   * @return the patch, or empty when it is neither
   */
  static Optional<Type> holding(@NonNull Type type) {
    return patch(type) && !type.is(Shaped.Place.class) ? Optional.of(type) : of(type).map(Perpatch::patch);
  }

  /**
   * Returns the placeholder a patch is named by in a path: its simple name,
   * its first letter in lower case, in braces.
   *
   * @param patch the patch
   * @return the placeholder, such as {@code {world}}
   */
  public static String placeholder(@NonNull Type patch) {
    return String.format("{%s%s}", patch.name().substring(0, 1).toLowerCase(Locale.ROOT), patch.name().substring(1));
  }

  /**
   * Lists the patches a type's owner holds: those its shapes are read as, in
   * the outermost type it is written in and in what that type extends, nested
   * at any depth.
   *
   * @param type the type
   * @return the patches, each once
   */
  public static List<Type> held(@NonNull Type type) {
    return type.outermost().lineage().stream()
        .flatMap(Perpatch::nested)
        .flatMap(each -> Interpreted.own(each).stream())
        .filter(Perpatch::patch)
        .distinct()
        .toList();
  }

  /**
   * Whether a type is one per patch through what it extends: a patch's
   * part, or a shape one per patch.
   *
   * @param type the type
   * @return true when it is
   */
  static boolean redefined(@NonNull Type type) {
    return type.supertypes().stream()
        .anyMatch(each -> part(each) || named(each).isPresent() || redefined(each));
  }

  /**
   * Whether a type is a patch.
   *
   * @param type the type
   * @return true when it extends {@link Patch}
   */
  static boolean patch(@NonNull Type type) {
    return type.is(Patch.class) && !type.isExactly(Patch.class);
  }

  /**
   * Finds the patch's placeholder in a shape's path, or in that of the nearest
   * shape it extends with one.
   *
   * @param type the type
   * @return the placeholder, or empty when none names a patch
   */
  static Optional<String> named(@NonNull Type type) {
    return type.lineage().stream()
        .flatMap(each -> Path.of(each).stream())
        .flatMap(path -> Path.patch(path.shown()).stream())
        .findFirst();
  }

  /**
   * Whether each node a type holds is a patch.
   *
   * @param type the type
   * @return true when it is read as a patch
   */
  static boolean each(@NonNull Type type) {
    return Interpreted.of(type).filter(read -> patch(read.as())).isPresent();
  }

  /**
   * Whether a type is a patch's own part, or redefines one.
   *
   * @param type the type
   * @return true when it is
   */
  private static boolean part(Type type) {
    return Located.inside(type, Perpatch::patch).isPresent() || Redefined.of(type).stream()
        .flatMap(redefined -> redefined.shapes().stream())
        .anyMatch(Perpatch::part);
  }

  /**
   * Streams the types nested in a type, at any depth.
   *
   * @param type the type
   * @return the types, each before those nested in it
   */
  private static Stream<Type> nested(Type type) {
    return type.nested().stream().flatMap(each -> Stream.concat(Stream.of(each), nested(each)));
  }

  /**
   * Gives the patch each shape is one per.
   */
  public record Finds() implements Rule.Compile<Perpatch> {

    @Override
    public Outcome<Perpatch> process(@NonNull Element element) {
      return element instanceof Type type
          ? Perpatch.of(type).<Outcome<Perpatch>>map(Outcome::of).orElseGet(Outcome::holds)
          : Outcome.holds();
    }
  }
}
