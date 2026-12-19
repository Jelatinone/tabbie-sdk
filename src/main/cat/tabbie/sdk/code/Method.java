package cat.tabbie.sdk.code;

import java.lang.reflect.AccessFlag;
import java.util.List;

import lombok.NonNull;

/**
 * A method written in a type, those the compiler adds left out. Whether it is
 * abstract, static or public is in its {@link #flags() flags}.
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
   * Whether it is a default method: an interface's public method with neither
   * {@code ABSTRACT} nor {@code STATIC}.
   *
   * @return true when it is
   * @apiNote derived from {@link #flags()} and {@link #parent()}
   */
  default boolean defaulted() {
    return parent().filter(Type.Interface.class::isInstance).isPresent() && flags().contains(AccessFlag.PUBLIC)
        && !flags().contains(AccessFlag.ABSTRACT) && !flags().contains(AccessFlag.STATIC);
  }

  /**
   * Returns the methods it overrides: those of the types its type extends
   * with its name, taking the same types, nearest first.
   *
   * @return the methods, empty when it overrides none
   * @apiNote derived from {@link #parent()}, {@link #name()} and
   *          {@link #arguments()}
   */
  default List<Method> overridden() {
    List<String> taken = arguments().stream().map(Use::qualified).toList();
    return parent().filter(Type.class::isInstance).map(Type.class::cast).stream()
        .flatMap(type -> type.lineage().stream().skip(1))
        .flatMap(each -> each.methods().stream())
        .filter(each -> each.name().equals(name())
            && each.arguments().stream().map(Use::qualified).toList().equals(taken))
        .toList();
  }
}
