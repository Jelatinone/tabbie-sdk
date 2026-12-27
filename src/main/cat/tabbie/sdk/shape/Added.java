package cat.tabbie.sdk.shape;

import java.util.List;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Rule;
import lombok.NonNull;

/**
 * What an interface that is neither registered nor carries
 * {@link Shaped @Shaped} adds to: the types it extends directly that are
 * registered or shapes, or extend one. It is what it extends, with more:
 * whatever is written in it, such as shapes, documents or a moment acting at
 * a {@link cat.tabbie.sdk.moment.Call call}, belongs to each of it, and is
 * laid out inside it. So a family's {@code interface Worlds extends World} is
 * each World with what the family puts in it, and
 * {@code interface SettingsStarting extends ServerProperties, Moment<Start>}
 * is that file, with what happens at a start. It is so wherever it is
 * written, and it applies only where what it adds to does, as
 * {@link cat.tabbie.sdk.target.Applies.Under} reads. One registered is a new
 * kind of what it extends instead, one carrying {@code @Shaped}
 * {@link Redefined redefines} it, and a record is a value of it.
 *
 * @param about the type
 * @param to    what it adds to, in the order it extends them, at least one
 */
public record Added(@NonNull Type about, @NonNull List<Type> to) implements Fact {

  /**
   * Copies what it adds to.
   */
  public Added {
    to = List.copyOf(to);
  }

  /**
   * Finds what a type adds to.
   *
   * @param type the type
   * @return what it adds to, or empty when it adds to nothing
   */
  public static Optional<Added> of(@NonNull Type type) {
    if (!(type instanceof Type.Interface) || type.has(Shaped.class) || type.has(Registered.class)) {
      return Optional.empty();
    }
    return Optional.of(type.supertypes().stream()
        .filter(each -> each.lineage().stream()
            .anyMatch(defined -> defined.has(Registered.class) || Path.of(defined).isPresent()))
        .toList())
        .filter(to -> !to.isEmpty())
        .map(to -> new Added(type, to));
  }

  /**
   * Returns what it is in the end: the first type it adds to, or what that
   * one adds to in turn.
   *
   * @return the registered type or shape it adds to
   */
  public Type target() {
    return of(to.getFirst()).map(Added::target).orElse(to.getFirst());
  }

  /**
   * Gives what each type adds to.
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
