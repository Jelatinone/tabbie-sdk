package cat.tabbie.sdk.code;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements;

import lombok.NonNull;

/**
 * A declared type: what it extends, its members, and the types written in it.
 * Its kind is which of five it is: a {@link Record}, the only kind with
 * components; an {@link Enum}, the only kind with constants; an
 * {@link Annotation}; an {@link Interface}; or a {@link Class}, any other.
 * Inside this interface those names hide {@code java.lang}'s, which are
 * written in full here.
 */
public sealed interface Type extends Element
    permits Type.Class, Type.Record, Type.Interface, Type.Annotation, Type.Enum, Compile.OfType, Runtime.OfType {

  /**
   * Reads a loaded type, as the registry does.
   *
   * @param loaded the type, as loaded
   * @return the type, as the kind it is
   */
  static Type of(@NonNull java.lang.Class<?> loaded) {
    return Runtime.type(loaded);
  }

  /**
   * Reads a type the compiler sees, as the processor does.
   *
   * @param element  the type's element
   * @param elements the compiler's utilities for elements
   * @return the type, as the kind it is
   */
  static Type of(@NonNull TypeElement element, @NonNull Elements elements) {
    return Compile.type(element, elements);
  }

  /**
   * Returns its canonical name.
   *
   * @return the name, such as {@code acme.content.Addon.Addons.Archives}
   */
  @NonNull
  String qualified();

  /**
   * Returns its binary name, the one a class loader loads it by.
   *
   * @return the name, such as {@code acme.content.Addon$Addons$Archives}
   */
  @NonNull
  String binary();

  /**
   * Returns the types it extends directly, as written, with their type
   * arguments and the annotations written on them: its superclass, unless
   * that is {@code Object}, then its interfaces, in order.
   *
   * @return the types, empty when it extends none but {@code Object}
   */
  @NonNull
  List<Use.Declared> extended();

  /**
   * Returns the type variables it declares, in order.
   *
   * @return the variables, empty when it declares none
   */
  @NonNull
  List<Variable> variables();

  /**
   * Returns the types written in it.
   *
   * @return the nested types
   */
  @NonNull
  List<Type> nested();

  /**
   * Returns the methods written in it, by name: those the compiler adds left
   * out, and a record's accessors, since its components stand for them, as
   * they do for its fields.
   *
   * @return the methods
   */
  @NonNull
  List<Method> methods();

  /**
   * Returns the fields written in it: an interface's constants, a class's
   * fields, a record's or an enum's static fields.
   *
   * @return the fields
   */
  @NonNull
  List<Field> fields();

  /**
   * Returns its constructors, those the language implies included.
   *
   * @return the constructors, empty for an interface
   */
  @NonNull
  List<Constructor> constructors();

  /**
   * Returns the type, as loaded.
   *
   * @return the type, or empty while its module compiles
   */
  @NonNull
  Optional<java.lang.Class<?>> reflected();

  /**
   * Names one of its members as a refusal names it, after its own name, even
   * one it inherits: {@code Java.operators}.
   *
   * @param member the method, component or nested type
   * @return the member's name within this type
   * @apiNote derived from {@link #display()}
   */
  default String display(@NonNull Element member) {
    return String.format("%s.%s", display(), member.name());
  }

  /**
   * Returns the types it extends directly, without {@code Object}.
   *
   * @return the supertypes, in the order {@link #extended()} gives them
   * @apiNote derived from {@link #extended()}
   */
  default List<Type> supertypes() {
    return extended().stream().map(Use.Declared::type).toList();
  }

  /**
   * Returns the type it is written in.
   *
   * @return the outer type, or empty for a top-level type
   * @apiNote derived from {@link #parent()}
   */
  default Optional<Type> outer() {
    return parent().filter(Type.class::isInstance).map(Type.class::cast);
  }

  /**
   * Returns the outermost type it is written in.
   *
   * @return that type, itself when it is top-level
   * @apiNote derived from {@link #outer()}
   */
  default Type outermost() {
    return outer().map(Type::outermost).orElse(this);
  }

  /**
   * Returns its lineage: itself, then each type it extends, nearest first,
   * each once, however many ways it is reached. A type's supertypes come in
   * the order {@link #extended()} gives them, before any of theirs.
   *
   * @return the types, itself first
   * @apiNote derived from {@link #supertypes()}
   */
  default List<Type> lineage() {
    List<Type> found = new ArrayList<>();
    Set<Type> seen = new HashSet<>();
    Deque<Type> pending = new ArrayDeque<>(List.of(this));
    while (!pending.isEmpty()) {
      Type next = pending.removeFirst();
      if (seen.add(next)) {
        found.add(next);
        pending.addAll(next.supertypes());
      }
    }
    return List.copyOf(found);
  }

  /**
   * Returns what it gives a generic type as its first type argument, such as
   * the fact a rule gives, as {@link #given(Variable)} finds it.
   *
   * @param of the generic type, which it extends
   * @return the argument, or empty when it doesn't extend it, or extends it
   *         without an argument
   * @apiNote derived from {@link #lineage()}, {@link #variables()} and
   *          {@link #given(Variable)}
   */
  default Optional<Use> argument(@NonNull java.lang.Class<?> of) {
    return lineage().stream()
        .filter(each -> each.isExactly(of))
        .findFirst()
        .flatMap(generic -> generic.variables().stream().findFirst())
        .flatMap(this::given);
  }

  /**
   * Returns what it gives a type variable of a type it extends. A type between
   * them passing a variable of its own on is followed, so where
   * {@code Stage<C> extends Moment<C>}, {@code Boot extends Stage<Start>}
   * gives {@code Moment}'s variable {@code Start}.
   *
   * @param variable the variable
   * @return the argument, as written where it is given, which is still a
   *         variable when it is one of this type's own; or empty when it
   *         doesn't extend the variable's type, or extends it without an
   *         argument
   * @apiNote derived from {@link #extended()} and {@link #variables()}
   */
  default Optional<Use> given(@NonNull Variable variable) {
    return given(variable, Map.of());
  }

  /**
   * Returns what it gives a type variable of a type it extends, with what is
   * known of its own variables.
   *
   * @param variable the variable
   * @param bound    what each of its own variables was given, by a type
   *                 extending it, empty when none was
   * @return the argument, or empty when it doesn't extend the variable's type
   *         with one
   */
  private Optional<Use> given(Variable variable, Map<Variable, Use> bound) {
    for (Use.Declared use : extended()) {
      List<Variable> variables = use.type().variables();
      List<Use> arguments = use.arguments();
      Map<Variable, Use> passed = new HashMap<>();
      for (int index = 0; index < Math.min(variables.size(), arguments.size()); index++) {
        Use argument = arguments.get(index);
        passed.put(variables.get(index), argument instanceof Use.Variable named && bound.containsKey(named.variable())
            ? bound.get(named.variable())
            : argument);
      }
      Optional<Use> found = passed.containsKey(variable)
          ? Optional.of(passed.get(variable))
          : use.type().given(variable, passed);
      if (found.isPresent()) {
        return found;
      }
    }
    return Optional.empty();
  }

  /**
   * Whether it is, or extends, a type the SDK or the JDK declares.
   *
   * @param type the type
   * @return true when it is the type or a subtype of it
   * @apiNote derived from {@link #lineage()}
   */
  default boolean is(@NonNull java.lang.Class<?> type) {
    return lineage().stream().anyMatch(each -> each.isExactly(type));
  }

  /**
   * Whether it is, or extends, another type as a reader sees it.
   *
   * @param other the other type
   * @return true when it is the other or a subtype of it
   * @apiNote derived from {@link #lineage()}
   */
  default boolean is(@NonNull Type other) {
    return lineage().contains(other);
  }

  /**
   * Whether it is exactly a type, not a subtype of it.
   *
   * @param type the type
   * @return true when it is that type itself
   * @apiNote derived from {@link #qualified()}
   */
  default boolean isExactly(@NonNull java.lang.Class<?> type) {
    return qualified().equals(type.getCanonicalName());
  }

  /**
   * A class that is none of the other kinds.
   */
  sealed interface Class extends Type permits Compile.OfClass, Runtime.OfClass {
  }

  /**
   * A record, the only kind with components.
   */
  sealed interface Record extends Type permits Compile.OfRecord, Runtime.OfRecord {

    /**
     * Returns its components, in order.
     *
     * @return the components
     */
    @NonNull
    List<Component> components();
  }

  /**
   * An interface that is no annotation.
   */
  sealed interface Interface extends Type permits Compile.OfInterface, Runtime.OfInterface {
  }

  /**
   * An annotation, whose methods are its elements.
   */
  sealed interface Annotation extends Type permits Compile.OfAnnotation, Runtime.OfAnnotation {
  }

  /**
   * An enum, the only kind with constants.
   */
  sealed interface Enum extends Type permits Compile.OfEnum, Runtime.OfEnum {

    /**
     * Returns its constants' names, in order.
     *
     * @return the names
     */
    @NonNull
    List<String> constants();
  }
}
