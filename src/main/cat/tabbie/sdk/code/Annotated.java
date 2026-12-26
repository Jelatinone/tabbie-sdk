package cat.tabbie.sdk.code;

import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Optional;

import lombok.NonNull;

/**
 * Something annotations are written on: an {@link Element element}, a
 * {@link Use type where it is used}, or a {@link Variable type variable}. A
 * reader gives only the annotations; everything else here is worked out from
 * them.
 */
public sealed interface Annotated permits Element, Use, Variable {

  /**
   * Returns the annotations written on it.
   *
   * @return their values, in the order they are written, empty when none is
   */
  @NonNull
  List<Values> annotations();

  /**
   * Returns one annotation written on it.
   *
   * @param annotation the annotation's type
   * @return its values, or empty when it isn't written there
   */
  default Optional<Values> annotation(@NonNull Class<? extends Annotation> annotation) {
    return annotations().stream().filter(each -> each.type().isExactly(annotation)).findFirst();
  }

  /**
   * Whether an annotation is written on it.
   *
   * @param annotation the annotation's type
   * @return true when it is
   * @apiNote derived from {@link #annotation(Class)}
   */
  default boolean has(@NonNull Class<? extends Annotation> annotation) {
    return annotation(annotation).isPresent();
  }

  /**
   * Returns the types of the annotations written on it.
   *
   * @return the annotations' types, in the order they are written
   */
  default List<Type> annotated() {
    return annotations().stream().<Type>map(Values::type).toList();
  }

  /**
   * Returns the annotations written on it whose own type carries a
   * meta-annotation, such as each modifier bounding a parameter.
   *
   * @param meta the meta-annotation
   * @return the annotations' types, in the order they are written, empty
   *         when none carries it
   */
  default List<Type> marked(@NonNull Class<? extends Annotation> meta) {
    return annotated().stream().filter(type -> type.has(meta)).toList();
  }
}
