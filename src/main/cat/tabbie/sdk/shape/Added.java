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
 * The shapes a type without {@link Shaped @Shaped} adds to: those it extends
 * directly that have a path, their own or one they keep in turn. It is the
 * same file or folder with more behaviour, such as a moment acting on it at a
 * {@link cat.tabbie.sdk.moment.Call call}, so it is no shape of its own; one
 * carrying {@code @Shaped} {@link Redefined redefines} them instead.
 *
 * @param about  the type
 * @param shapes the shapes, in the order it extends them, at least one
 */
public record Added(@NonNull Type about, @NonNull List<Type> shapes) implements Fact {

  /**
   * Copies the shapes.
   */
  public Added {
    shapes = List.copyOf(shapes);
  }

  /**
   * Finds the shapes a type adds to.
   *
   * @param type the type
   * @return the shapes, or empty when it adds to none
   */
  public static Optional<Added> of(@NonNull Type type) {
    if (type.has(Shaped.class)) {
      return Optional.empty();
    }
    return Optional.of(type.supertypes().stream()
        .filter(each -> each.lineage().stream().anyMatch(shape -> Path.of(shape).isPresent()))
        .toList())
        .filter(shapes -> !shapes.isEmpty())
        .map(shapes -> new Added(type, shapes));
  }

  /**
   * Gives the shapes each type adds to.
   */
  public record Finds() implements Rule.Compile<Added> {

    @Override
    public Outcome<Added> process(@NonNull Element element) {
      return element instanceof Type type
          ? Added.of(type).<Outcome<Added>>map(Outcome::of).orElseGet(Outcome::holds)
          : Outcome.holds();
    }
  }
}
