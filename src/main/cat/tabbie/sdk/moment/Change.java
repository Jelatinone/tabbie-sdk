package cat.tabbie.sdk.moment;

import java.io.IOException;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import lombok.NonNull;

/**
 * A parameter's value before and after a change, as a change method is given
 * it. A change method carries the parameter's
 * {@link cat.tabbie.sdk.metatabbie.Parameter @Parameter} beside a change
 * annotation, such as {@link After}, and takes one {@code Change} of the
 * parameter's type; it binds by the key, so its name is free. It sits on the
 * type declaring the parameter, or on one extending it. A change no method
 * takes applies at the next start, and Tabbie says so.
 *
 * @param <Value> the parameter's type
 */
public interface Change<Value> {

  /**
   * Returns the value before the change.
   *
   * @return the old value
   */
  @NonNull
  Value before();

  /**
   * Returns the value after the change.
   *
   * @return the new value
   */
  @NonNull
  Value after();

  /**
   * Makes a change from two values, as the runner and tests do.
   *
   * @param <Value> the values' type
   * @param before  the old value
   * @param after   the new value
   * @return the change
   */
  static <Value> Change<Value> of(@NonNull Value before, @NonNull Value after) {
    return new Of<>(before, after);
  }

  /**
   * Picks a part of the value, so a method reacts to the parts it applies,
   * as in {@code change.map(Rcon::port).ifChanged(...)}.
   *
   * @param <Part> the part's type
   * @param part   reads the part from a value
   * @return the part before and after
   */
  default <Part> Change<Part> map(@NonNull Function<? super Value, ? extends Part> part) {
    return of(part.apply(before()), part.apply(after()));
  }

  /**
   * Whether the value differs after the change.
   *
   * @return true when before and after differ
   */
  default boolean changed() {
    return !Objects.equals(before(), after());
  }

  /**
   * Acts on the new value when it differs from the old one.
   *
   * @param action what to do with the new value
   * @throws IOException when the action fails or is refused
   */
  default void ifChanged(@NonNull Action<? super Value> action) throws IOException {
    if (changed()) {
      action.apply(after());
    }
  }

  /**
   * What a change method does with a new value, which may send dialogue.
   *
   * @param <Value> the value's type
   */
  @FunctionalInterface
  interface Action<Value> {

    /**
     * Acts on a new value.
     *
     * @param after the new value
     * @throws IOException when the action fails or is refused
     */
    void apply(@NonNull Value after) throws IOException;
  }

  /**
   * Marks a change method run live, while the game runs, once the change is
   * kept, such as typing {@code difficulty hard} into the game. It is void.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.METHOD)
  @Ruled(Change.Check.class)
  @interface After {
  }

  /**
   * A change of two given values.
   *
   * @param before the old value
   * @param after  the new value
   * @param <Value> the values' type
   */
  record Of<Value>(@NonNull Value before, @NonNull Value after) implements Change<Value> {
  }

  /**
   * The rules of {@code @Change.After}: a change method names, with
   * {@code @Parameter}, a parameter its type declares or inherits, and is a
   * void default method taking one change of that parameter's type.
   */
  final class Check implements Rule {

    /**
     * Makes the rule, as {@link Rule} does, once, by this constructor.
     */
    public Check() {
    }

    @Override
    public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
      String name = declaration.type().display();
      return declaration.type().methods().stream()
          .filter(method -> method.has(Change.After.class))
          .flatMap(method -> change(String.format("%s.%s", name, method.name()), method, declaration).stream());
    }

    /**
     * A change method names, with {@code @Parameter}, a parameter its type
     * declares or inherits, and is a void default method taking one change of
     * that parameter's type.
     *
     * @param at          the method, as a refusal names it, such as
     *                    {@code Vanilla.start}
     * @param method      the change method
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    private static List<Reason.Declaration> change(String at, Declaration.Method method, Declaration declaration) {
      Optional<String> key = method.annotation(Parameter.class).flatMap(written -> written.string("value"));
      if (key.isEmpty()) {
        return List.of(new Reason.Declaration.Displaced(at, "Change.After",
            "a method carrying the @Parameter of the parameter it watches"));
      }
      Optional<Declaration.Parameter> watched = Stream.concat(declaration.parameters().stream(),
          declaration.inherited().stream())
          .filter(parameter -> parameter.key().equals(key.get()))
          .findFirst();
      if (watched.isEmpty()) {
        return List.of(new Refusal.Unmatched(at, key.get()));
      }
      String value = watched.get().type().boxed();
      List<Declaration.Use> arguments = method.arguments();
      boolean fits = method.defaulted() && method.returns().is(void.class) && arguments.size() == 1
          && arguments.getFirst().is(Change.class) && arguments.getFirst().arguments().size() == 1
          && arguments.getFirst().arguments().getFirst().qualified().equals(value);
      return fits
          ? List.of()
          : List.of(new Reason.Declaration.Unfit(at, "Change.After", String.format(
              "is a void default method taking one Change<%s>", value.substring(value.lastIndexOf('.') + 1))));
    }
  }

  /**
   * Why a declaration breaks these rules.
   */
  sealed interface Refusal extends Reason.Declaration {

    /**
     * A change method watching a key no parameter of its type, or of what it
     * extends, has.
     *
     * @param declaration the change method, within its type
     * @param key         the key it names
     */
    record Unmatched(@NonNull String declaration, @NonNull String key) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s watches the parameter %s, but nothing here or in what it extends declares one by that key. Name a \
            parameter's key.""", declaration, key);
      }
    }
  }

}
