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

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.rule.Moment;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import lombok.NonNull;

/**
 * A parameter's value before and after a change, as a change method is given
 * it. A change method is a hook marked {@link After}. Naming no parameter, it
 * runs after any change to its type's parameters. Naming one by its key, as
 * {@code @Change.After("difficulty")}, it runs only after a change to that
 * parameter, binding by the key, so its name is free, and takes one
 * {@code Change} of the parameter's type. It sits on the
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
   * Marks a change method run live, while the game runs, once a change is
   * kept, such as typing {@code difficulty hard} into the game. It is void.
   * Naming no parameter, it runs after any change to its type's parameters;
   * naming one by its key, after a change to that parameter alone.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.METHOD)
  @Hook(hands = Change.class)
  @Ruled({Change.WatchesKnownParameter.class, Change.TakesItsChange.class})
  @interface After {

    /**
     * Returns the key of the parameter the change method watches.
     *
     * @return the key, such as {@code difficulty}, or empty to watch every
     *         parameter of its type
     */
    String value() default "";

    /**
     * Returns the order the change method runs at among those watching one
     * change.
     *
     * @return the order, 1 or more, 1 by default
     */
    int order() default 1;
  }

  /**
   * A change about to happen, to a parameter or a field of the bundle it
   * returns: the {@link Moment} a rule asks for to refuse it, such as
   * {@link cat.tabbie.sdk.modifier.Min.AtLeast}.
   *
   * @param <Value> the parameter's type
   * @param about   the method or field
   * @param before  the old value
   * @param after   the new value
   */
  record Before<Value>(@NonNull Element about, @NonNull Value before, @NonNull Value after)
      implements Change<Value>, Moment {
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

  /**
   * The parameter a change method names, when it names one, is one its type
   * declares or inherits.
   */
  record WatchesKnownParameter() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      return watches(method)
          .filter(key -> watched(type, key).isEmpty())
          .map(key -> Reason.Declaration.of(WatchesKnownParameter.class, type.display(method),
              "%s watches the parameter %s, but nothing here or in what it extends declares one by that key.", key)
              .withFix(new Fix.Help("Name a parameter's key.")));
    }
  }

  /**
   * A change method naming a parameter is a void default method taking one
   * change of its parameter's type; one naming none takes no change, since
   * it has none to be handed.
   */
  @Require(WatchesKnownParameter.class)
  record TakesItsChange() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      if (watches(method).isEmpty()) {
        return method.arguments().stream().anyMatch(argument -> argument.is(Change.class))
            ? Optional.of(Reason.Declaration.of(TakesItsChange.class, type.display(method),
                "%s takes a Change, but names no parameter, so it runs after any change and has none to take.")
                .withFix(new Fix.Help("Name the parameter in @Change.After, or take no Change.")))
            : Optional.empty();
      }
      return watches(method).flatMap(key -> watched(type, key)).flatMap(watched -> {
        String value = watched.type().boxed();
        List<Use> arguments = method.arguments();
        boolean fits = method.defaulted() && method.returns().is(void.class) && arguments.size() == 1
            && arguments.getFirst().is(Change.class) && arguments.getFirst().arguments().size() == 1
            && arguments.getFirst().arguments().getFirst().qualified().equals(value);
        return fits
            ? Optional.empty()
            : Optional.of(Reason.Declaration.unfit(TakesItsChange.class, type.display(method),
                "Change.After", String.format("is a void default method taking one Change<%s>",
                    value.substring(value.lastIndexOf('.') + 1))));
      });
    }
  }

  /**
   * Reads the key a change method's {@code @Change.After} names.
   *
   * @param method the change method
   * @return the key, or empty when it names none
   */
  private static Optional<String> watches(Method method) {
    return method.annotation(After.class)
        .flatMap(written -> written.string("value"))
        .filter(key -> !key.isEmpty());
  }

  /**
   * Finds the parameter a type declares or inherits under a key.
   *
   * @param type the type
   * @param key  the key
   * @return the parameter, or empty when none has that key
   */
  private static Optional<Parameter.Declared> watched(Type type, String key) {
    return Stream.concat(Parameter.Declared.declaredOn(type).stream(), Parameter.Declared.inheritedBy(type).stream())
        .filter(parameter -> parameter.key().equals(key))
        .findFirst();
  }

}
