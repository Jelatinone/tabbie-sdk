package cat.tabbie.sdk.moment;

import java.io.IOException;
import java.util.Objects;
import java.util.function.Function;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.rule.Event;
import lombok.NonNull;

/**
 * A parameter's value before and after users change it, as a
 * {@link Moment moment} at the parameter's document is handed it. It may leave
 * the value as it was: then {@link #before()} and {@link #after()} are equal,
 * and {@link #changed()} is false. A change no moment takes applies at the
 * next start, and Tabbie says so.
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
   * A change about to happen, to a parameter or a field of the bundle it
   * holds: the {@link Event} a rule asks for to refuse it, such as
   * {@link cat.tabbie.sdk.modifier.Min.AtLeast}.
   *
   * @param <Value> the parameter's type
   * @param about   the method or field
   * @param before  the old value
   * @param after   the new value
   */
  record Before<Value>(@NonNull Element about, @NonNull Value before, @NonNull Value after)
      implements Change<Value>, Event {
  }

  /**
   * A change of two given values.
   *
   * @param before  the old value
   * @param after   the new value
   * @param <Value> the values' type
   */
  record Of<Value>(@NonNull Value before, @NonNull Value after) implements Change<Value> {
  }
}
