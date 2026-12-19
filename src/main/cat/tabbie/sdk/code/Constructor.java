package cat.tabbie.sdk.code;

import java.util.List;

import lombok.NonNull;

/**
 * A constructor of a type, those the language implies included, such as a
 * record's canonical one. It is named as source names it, by its type's
 * simple name.
 */
public sealed interface Constructor extends Element permits Compile.OfConstructor, Runtime.OfConstructor {

  /**
   * Returns the types of what it takes, as written, in order.
   *
   * @return the types, empty when it takes nothing
   */
  @NonNull
  List<Use> arguments();
}
