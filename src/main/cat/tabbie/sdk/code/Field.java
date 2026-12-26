package cat.tabbie.sdk.code;


import lombok.NonNull;

/**
 * A field written in a type: an interface's constant, or a class's field. A
 * record's components and an enum's constants are not its fields.
 */
public sealed interface Field extends Element permits Compile.OfField, Runtime.OfField {

  /**
   * Returns its type, as written.
   *
   * @return the type
   */
  @NonNull
  Use type();
}
