package cat.tabbie.sdk.moment;

import java.io.IOException;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Objects;
import java.util.function.Function;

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
}
