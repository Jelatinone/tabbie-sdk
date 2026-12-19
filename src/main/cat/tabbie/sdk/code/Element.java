package cat.tabbie.sdk.code;

import java.lang.reflect.AccessFlag;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import lombok.NonNull;

/**
 * Something declared in code, with the annotations written on it: a module, a
 * package, a type, or a type's method, constructor, field or record
 * component. What it is, is which of these it is, so a rule handed an element
 * switches over it.
 */
public sealed interface Element extends Annotated permits Module, Package, Type, Method, Constructor, Field,
    Component {

  /**
   * Returns its simple name.
   *
   * @return the name, such as {@code Archives}; a package's or a module's
   *         whole name, empty for the unnamed ones
   */
  @NonNull
  String name();

  /**
   * Returns its access flags that are modifiers in source, written or implied
   * by the language, such as an interface's {@code ABSTRACT}.
   *
   * @return the flags, empty for a module, a package or a record component
   */
  @NonNull
  Set<AccessFlag> flags();

  /**
   * Returns what it is written in: a member's type, a nested type's outer
   * one, a top-level type's package, a package's module.
   *
   * @return the parent, or empty for a module
   */
  @NonNull
  Optional<Element> parent();

  /**
   * Returns the types around it, nearest first: itself when it is a type,
   * then each type it is written in, outwards.
   *
   * @return the types, empty for a module or a package
   * @apiNote derived from {@link #parent()}
   */
  default List<Type> around() {
    List<Type> around = new ArrayList<>();
    for (Optional<Element> each = Optional.of(this); each.isPresent(); each = each.get().parent()) {
      if (each.get() instanceof Type type) {
        around.add(type);
      }
    }
    return List.copyOf(around);
  }

  /**
   * Names it within the types it is written in, as a refusal names it.
   *
   * @return the name, such as {@code Java.operators}
   * @apiNote derived from {@link #parent()} and {@link #name()}
   */
  default String display() {
    return parent()
        .filter(Type.class::isInstance)
        .map(outer -> String.format("%s.%s", outer.display(), name()))
        .orElse(name());
  }
}
