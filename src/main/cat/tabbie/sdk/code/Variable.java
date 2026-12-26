package cat.tabbie.sdk.code;

import lombok.NonNull;

/**
 * A type variable as the type, method or constructor declaring it writes it,
 * with the annotations written there, such as {@code @Ruled Called} on
 * {@link cat.tabbie.sdk.moment.Moment Moment}. A type extending the one
 * declaring it gives it an argument, which {@link Type#given(Variable)} finds.
 * It is declared in its declaration's heading, so it is no {@link Element}:
 * an annotation written on a type's variable is read at that type.
 */
public sealed interface Variable extends Annotated permits Compile.OfVariable, Runtime.OfVariable {

  /**
   * Returns its name, as its type writes it.
   *
   * @return the name, such as {@code Called}
   */
  @NonNull
  String name();

  /**
   * Returns what declares it: a type, a method or a constructor.
   *
   * @return the declaration
   */
  @NonNull
  Element declaring();

  /**
   * Names it within its type, as a refusal names it.
   *
   * @return the name, such as {@code Moment<Called>}
   * @apiNote derived from {@link #declaring()} and {@link #name()}
   */
  default String display() {
    return String.format("%s<%s>", declaring().display(), name());
  }
}
