package cat.tabbie.sdk.shape;

import java.util.List;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Rule;
import lombok.NonNull;

/**
 * The shapes a type carrying {@link Shaped @Shaped} redefines: those it
 * extends directly that have a path, their own or one they keep in turn. A
 * type extending a shape without it adds to the shape, as a moment acting on
 * the file does, and redefines nothing.
 *
 * @param about  the type
 * @param shapes the shapes, in the order it extends them, at least one
 */
public record Redefined(@NonNull Type about, @NonNull List<Type> shapes) implements Fact {

  /**
   * Copies the shapes.
   */
  public Redefined {
    shapes = List.copyOf(shapes);
  }

  /**
   * Finds the shapes a type redefines.
   *
   * @param type the type
   * @return the shapes, or empty when it redefines none
   */
  public static Optional<Redefined> of(@NonNull Type type) {
    if (!type.has(Shaped.class)) {
      return Optional.empty();
    }
    return Optional.of(type.supertypes().stream()
        .filter(each -> each.lineage().stream().anyMatch(shape -> Path.of(shape).isPresent()))
        .toList())
        .filter(shapes -> !shapes.isEmpty())
        .map(shapes -> new Redefined(type, shapes));
  }

  /**
   * Gives the shapes each shape redefines.
   */
  public record Finds() implements Rule.Compile<Redefined> {

    @Override
    public Outcome<Redefined> process(@NonNull Element element) {
      return element instanceof Type type
          ? Redefined.of(type).<Outcome<Redefined>>map(Outcome::of).orElseGet(Outcome::holds)
          : Outcome.holds();
    }
  }
}
