package cat.tabbie.sdk.code;

import java.lang.reflect.AccessFlag;
import java.util.List;
import java.util.Optional;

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
   * Whether it is a record's accessor of one of its components, written or
   * implied, which carries what is written on the component wherever it may.
   *
   * @return true when it is
   * @apiNote derived from {@link #declaring()}, {@link #name()} and
   *          {@link #arguments()}
   */
  default boolean accessor() {
    return declaring() instanceof Type.Record record && arguments().isEmpty()
        && record.components().stream().anyMatch(component -> component.name().equals(name()));
  }

  /**
   * Whether it is a default method: an interface's public method with neither
   * {@code ABSTRACT} nor {@code STATIC}.
   *
   * @return true when it is
   * @apiNote derived from {@link #flags()} and {@link #declaring()}
   */
  default boolean defaulted() {
    return declaring() instanceof Type.Interface && flags().contains(AccessFlag.PUBLIC)
        && !flags().contains(AccessFlag.ABSTRACT) && !flags().contains(AccessFlag.STATIC);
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
