package cat.tabbie.sdk.shape;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Rule;
import lombok.NonNull;

/**
 * Where a shape is, from its root: the Cat's folder, or its patch's. Its path
 * continues that of the shape it is laid out inside; a redefinition writing
 * none stays where the shape it redefines is, and an {@link Added addition}
 * is where what it adds to is. It is no place in a Cat yet, since its
 * placeholders stand for names only a Cat fills in.
 *
 * @param about     the shape
 * @param parts     its whole path, empty when nothing gives it one
 * @param extension the extension its file has: the one it names itself, a
 *                  redefined or added-to shape's, or its form's first
 */
public record Located(@NonNull Type about, @NonNull List<String> parts, @NonNull Optional<String> extension)
    implements Fact {

  /**
   * Copies the parts.
   */
  public Located {
    parts = List.copyOf(parts);
  }

  /**
   * Works out where a shape is.
   *
   * @param type the shape
   * @return where it is
   */
  public static Located of(@NonNull Type type) {
    Optional<Located> extended = Redefined.of(type)
        .map(each -> of(each.shapes().getFirst()))
        .or(() -> Added.of(type).map(each -> of(each.target())));
    List<String> parts = Path.of(type)
        .map(own -> Stream.concat(inside(type)
            .filter(around -> !around.has(Registered.class) && around.is(Shaped.Place.class))
            .map(around -> of(around).parts().stream())
            .orElse(Stream.of()), own.parts().stream()).toList())
        .or(() -> extended.map(Located::parts))
        .orElse(List.of());
    return new Located(type, parts, type.annotation(Shaped.class)
        .flatMap(shaped -> shaped.string("extension"))
        .or(() -> extended.flatMap(Located::extension))
        .or(() -> Interpreted.of(type).flatMap(each -> each.extensions().stream().findFirst())));
  }

  /**
   * Returns the type a type is laid out inside: the one it is written in, or,
   * when that one is an {@link Added addition}, what it adds to. So what a
   * family writes in its {@code interface Worlds extends World} is laid out
   * inside each World, and what is written in an addition to a folder inside
   * that folder.
   *
   * @param type the type
   * @return the type it is inside, or empty for a top-level type
   */
  public static Optional<Type> inside(@NonNull Type type) {
    return type.outer().map(around -> Added.of(around).map(Added::target).orElse(around));
  }

  /**
   * Walks out through the types a type is laid out inside, nearest first, to
   * the first that passes a test.
   *
   * @param type the type
   * @param test the test
   * @return the nearest type around it passing the test, or empty when none
   *         does
   */
  static Optional<Type> inside(@NonNull Type type, @NonNull Predicate<Type> test) {
    return Stream.iterate(inside(type), Optional::isPresent, each -> inside(each.get()))
        .map(Optional::get)
        .filter(test)
        .findFirst();
  }

  /**
   * Shows it as a path.
   *
   * @return its parts joined by slashes, or a lone slash at the root
   */
  public String shown() {
    return parts.isEmpty() ? "/" : String.join("/", parts);
  }

  /**
   * Gives where each shape is.
   */
  public record Finds() implements Rule.Compile<Located> {

    @Override
    public Outcome<Located> process(@NonNull Element element) {
      return element instanceof Type type ? Outcome.of(Located.of(type)) : Outcome.holds();
    }
  }
}
