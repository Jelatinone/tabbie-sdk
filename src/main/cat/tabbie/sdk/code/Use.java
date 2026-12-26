package cat.tabbie.sdk.code;

import java.lang.invoke.MethodType;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import lombok.NonNull;

/**
 * A type as written where it is used, with the annotations written on it,
 * such as {@code @NonNull World}. It is declared nowhere, so it is no
 * {@link Element}. What it is, is which of five kinds it is: a
 * {@link Declared} type, with its type arguments; a {@link Variable type
 * variable}; a {@link Primitive}, {@code void} included; an {@link Array}; or a
 * {@link Wildcard}. So a rule handed a use switches over its kind. Inside this
 * interface, {@code Variable} names the kind, and the variable a type declares
 * is written in full.
 */
public sealed interface Use extends Annotated
    permits Use.Declared, Use.Variable, Use.Primitive, Use.Array, Use.Wildcard, Compile.OfUse, Runtime.OfUse {

  /**
   * Returns it as named, without type arguments: a declared type's canonical
   * name, a variable's name, a primitive's keyword, an array's element type's
   * name and brackets, or a wildcard as written.
   *
   * @return the name, such as {@code java.util.List}, {@code Called},
   *         {@code int} or {@code ? extends Fact}
   */
  @NonNull
  String qualified();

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
   * Whether it is written as the same type as another, its type arguments
   * included, as two moments at one call take it.
   *
   * @param other the other use
   * @return true when both name the same type in the same way
   * @apiNote derived from {@link #qualified()}; the kinds with more to compare
   *          compare it too
   */
  default boolean sameAs(@NonNull Use other) {
    return qualified().equals(other.qualified());
  }

  /**
   * Names it as a box names it: a primitive by its wrapper.
   *
   * @return the canonical name, such as {@code java.lang.Integer} for
   *         {@code int}, and its own for any other type
   * @apiNote derived from {@link #qualified()}
   */
  default String boxed() {
    return qualified();
  }

  /**
   * Names it as a refusal about a value's type does.
   *
   * @return such as {@code Instant} for a declared type, by its simple name,
   *         and any other kind as written
   * @apiNote derived from {@link #qualified()}; a declared type names its
   *          type
   */
  default String named() {
    return qualified();
  }

  /**
   * Shows it as its author wrote it, as a refusal shows it.
   *
   * @return the text, such as {@code Relation<Catalog.Line>}, each type named
   *         within the types it is written in
   * @apiNote derived from {@link #qualified()}; the kinds naming types show
   *          them within the types they are written in
   */
  default String display() {
    return qualified();
  }

  /**
   * A declared type, such as {@code Relation<Catalog.Line>}: a class,
   * interface, record, enum or annotation, with the type arguments written on
   * it.
   */
  sealed interface Declared extends Use permits Compile.OfDeclared, Runtime.OfDeclared {

    /**
     * Returns the type, as a reader sees it.
     *
     * @return the type
     */
    @NonNull
    Type type();

    /**
     * Returns its type arguments, as written.
     *
     * @return the arguments, empty when it has none
     */
    @NonNull
    List<Use> arguments();

    @Override
    default boolean sameAs(@NonNull Use other) {
      List<Use> mine = arguments();
      return other instanceof Declared them && qualified().equals(them.qualified())
          && mine.size() == them.arguments().size()
          && IntStream.range(0, mine.size()).allMatch(index -> mine.get(index).sameAs(them.arguments().get(index)));
    }

    @Override
    default String named() {
      return type().name();
    }

    @Override
    default String display() {
      return arguments().isEmpty()
          ? type().display()
          : String.format("%s<%s>", type().display(),
              arguments().stream().map(Use::display).collect(Collectors.joining(", ")));
    }
  }

  /**
   * A type variable, such as {@code Called} where {@code Moment} uses it.
   */
  sealed interface Variable extends Use permits Compile.OfVariableUse, Runtime.OfVariableUse {

    /**
     * Returns the variable, as its type, method or constructor declares it.
     *
     * @return the variable
     */
    cat.tabbie.sdk.code.@NonNull Variable variable();

    @Override
    default boolean sameAs(@NonNull Use other) {
      return other instanceof Variable them && variable().equals(them.variable());
    }
  }

  /**
   * A primitive, such as {@code int}, or {@code void} where a method returns
   * nothing.
   */
  sealed interface Primitive extends Use permits Compile.OfPrimitive, Runtime.OfPrimitive {

    @Override
    default String boxed() {
      return qualified().equals("void")
          ? qualified()
          : MethodType.methodType(Class.forPrimitiveName(qualified())).wrap().returnType().getCanonicalName();
    }
  }

  /**
   * An array of another use, such as {@code String[]}.
   */
  sealed interface Array extends Use permits Compile.OfArray, Runtime.OfArray {

    /**
     * Returns what it is an array of.
     *
     * @return the use, such as {@code String} for {@code String[]}
     */
    @NonNull
    Use component();

    @Override
    default boolean sameAs(@NonNull Use other) {
      return other instanceof Array them && component().sameAs(them.component());
    }

    @Override
    default String display() {
      return String.format("%s[]", component().display());
    }
  }

  /**
   * A wildcard type argument, such as {@code ?} or {@code ? extends Fact}.
   */
  sealed interface Wildcard extends Use permits Compile.OfWildcard, Runtime.OfWildcard {
  }
}
