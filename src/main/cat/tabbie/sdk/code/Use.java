package cat.tabbie.sdk.code;

import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import lombok.NonNull;

/**
 * A type as written where it is used, with the annotations written on it,
 * such as {@code @NonNull World}. It is declared nowhere, so it is no
 * {@link Element}.
 */
public sealed interface Use extends Annotated permits Compile.OfUse, Runtime.OfUse {

  /**
   * Returns the type's canonical name.
   *
   * @return the name
   */
  @NonNull
  String qualified();

  /**
   * Returns the type, as a reader sees it.
   *
   * @return the type, or empty for a type variable or primitive
   */
  @NonNull
  Optional<Type> type();

  /**
   * Returns its type arguments, as written.
   *
   * @return the arguments, empty when it has none
   */
  @NonNull
  List<Use> arguments();

  /**
   * Whether it is written as exactly a type the SDK or the JDK declares,
   * {@code void} and the primitives included.
   *
   * @param type the type
   * @return true when it is written as that type
   * @apiNote derived from {@link #qualified()}
   */
  default boolean is(@NonNull Class<?> type) {
    return qualified().equals(type.getCanonicalName());
  }

  /**
   * Names it as a box names it: a primitive by its wrapper.
   *
   * @return the canonical name, such as {@code java.lang.Integer} for
   *         {@code int}, and its own for any other type
   * @apiNote derived from {@link #qualified()}
   */
  default String boxed() {
    Class<?> primitive = Class.forPrimitiveName(qualified());
    return primitive == null ? qualified() : MethodType.methodType(primitive).wrap().returnType().getCanonicalName();
  }

  /**
   * Shows it as its author wrote it, as a refusal shows it.
   *
   * @return the text, such as {@code Relation<Catalog.Line>}, each type named
   *         within the types it is written in
   * @apiNote derived from {@link #type()} and {@link #arguments()}
   */
  default String display() {
    String name = type().map(Type::display).orElse(qualified());
    return arguments().isEmpty()
        ? name
        : String.format("%s<%s>", name, arguments().stream().map(Use::display).collect(Collectors.joining(", ")));
  }
}
