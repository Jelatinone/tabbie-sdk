package cat.tabbie.sdk.code;

import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Optional;

import lombok.NonNull;

/**
 * An annotation as written, its values by element name, with defaults.
 */
public sealed interface Values permits Compile.OfValues, Runtime.OfValues {

  /**
   * Returns the annotation's own type.
   *
   * @return the type
   */
  @NonNull
  Type.Annotation type();

  /**
   * Returns an element's values as text: a string as it is, an enum
   * constant by its name, a class by its canonical name.
   *
   * @param key the element's name
   * @return its values, one for a single value, empty when it has none
   */
  @NonNull
  List<String> strings(@NonNull String key);

  /**
   * Returns the types an element's class values name.
   *
   * @param key the element's name
   * @return the types, empty when it names none
   */
  @NonNull
  List<Type> types(@NonNull String key);

  /**
   * Returns the annotations an element's values are, such as those a
   * container for a repeated annotation holds.
   *
   * @param key the element's name
   * @return their values, empty when it holds none
   */
  @NonNull
  List<Values> annotations(@NonNull String key);

  /**
   * Returns the annotation itself, typed, so a rule reads its elements as
   * written, such as {@code min.value()}. While compiling, an element holding
   * a class can't be read this way; read it with {@link #types(String)}.
   *
   * @param <Written>  the annotation's type
   * @param annotation the annotation's type, which is this one's
   * @return the annotation
   * @throws IllegalArgumentException when it names another type
   * @throws IllegalStateException    when it can't be read as itself: one
   *                                  inside another's value, while compiling
   */
  @NonNull
  <Written extends Annotation> Written as(@NonNull Class<Written> annotation);

  /**
   * Returns an element's first value as text.
   *
   * @param key the element's name
   * @return the value, or empty when it has none or it is empty text, which
   *         the SDK's annotations default to for none
   * @apiNote derived from {@link #strings(String)}
   */
  default Optional<String> string(@NonNull String key) {
    return strings(key).stream().findFirst().filter(value -> !value.isEmpty());
  }
}
