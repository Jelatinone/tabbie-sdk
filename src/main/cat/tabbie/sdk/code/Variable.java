package cat.tabbie.sdk.code;

import lombok.NonNull;

/**
 * A type variable as the type declaring it writes it, with the annotations
 * written there, such as {@code @Ruled Called} on
 * {@link cat.tabbie.sdk.moment.Moment Moment}. A type extending the one
 * declaring it gives it an argument, which {@link Type#given(Variable)} finds.
 * It is declared in its type's heading, so it is no {@link Element}: an
 * annotation written on it is read at that type.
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
   * Returns the type declaring it.
   *
   * @return the type
   */
  @NonNull
  Type declaring();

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
