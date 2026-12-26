package cat.tabbie.sdk.code;

import java.util.List;
import java.util.Optional;

import lombok.NonNull;

/**
 * A method written in a type: those the compiler adds, and a record's
 * accessors, are left out. Whether it has a body, is a default or is static is
 * in its {@link #modifiers() modifiers}, which combine.
 */
public sealed interface Method extends Element permits Compile.OfMethod, Runtime.OfMethod {

  /**
   * Returns the type it returns, as written.
   *
   * @return the type, {@code void} for none
   */
  @NonNull
  Use returns();

  /**
   * Returns the types of what it takes, as written, in order.
   *
   * @return the types, empty when it takes nothing
   */
  @NonNull
  List<Use> arguments();

  /**
   * Returns the method, as loaded.
   *
   * @return the method, or empty while its module compiles
   */
  @NonNull
  Optional<java.lang.reflect.Method> reflected();

  /**
   * Returns the type it is written in.
   *
   * @return the type
   * @apiNote derived from {@link #parent()}
   */
  default Type declaring() {
    return parent().filter(Type.class::isInstance).map(Type.class::cast).orElseThrow();
  }

  /**
   * Returns the methods it overrides: those of the types its type extends
   * with its name, taking the same types, nearest first.
   *
   * @return the methods, empty when it overrides none
   * @apiNote derived from {@link #declaring()}, {@link #name()} and
   *          {@link #arguments()}
   */
  default List<Method> overridden() {
    List<String> taken = arguments().stream().map(Use::qualified).toList();
    return declaring().lineage().stream()
        .skip(1)
        .flatMap(each -> each.methods().stream())
        .filter(each -> each.name().equals(name())
            && each.arguments().stream().map(Use::qualified).toList().equals(taken))
        .toList();
  }
}
