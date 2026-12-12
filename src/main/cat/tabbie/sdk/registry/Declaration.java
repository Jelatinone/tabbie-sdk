package cat.tabbie.sdk.registry;

import java.lang.annotation.Annotation;
import java.lang.invoke.MethodType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import cat.tabbie.sdk.moment.Hook;
import cat.tabbie.sdk.moment.Verb;
import cat.tabbie.sdk.shape.Layout;
import cat.tabbie.sdk.target.Applies;
import lombok.NonNull;

/**
 * One declared type as both readers see it alike: the processor while a
 * module compiles, and the registry when it loads one. Each reader adapts
 * what it sees to a {@link Type}, a plain mirror of what is written, and the
 * {@link Rule rules} read declarations through it, so both readers refuse the
 * same declarations with the same messages.
 *
 * <p>
 * What a declaration says is read beside what it is about: how a shape is
 * laid out is {@link Layout}'s, what a type keeps is
 * {@link cat.tabbie.sdk.metatabbie.Metatabbie.Retained Retained}'s, and the
 * parameters it declares are
 * {@link cat.tabbie.sdk.metatabbie.Parameter.Declared Declared}'s.
 *
 * @param type the declared type, as a reader sees it
 */
public record Declaration(@NonNull Type type) {

  /**
   * Something annotations are written on, as a reader sees it: a type, a
   * method, a record component, or a type where it is used. A reader gives
   * only the annotations; everything else here is read from them alike.
   */
  public interface Annotated {

    /**
     * Returns the annotations written on it.
     *
     * @return their values, in the order they are written, empty when none
     *         is
     */
    @NonNull
    List<Values> annotations();

    /**
     * Returns one annotation written on it.
     *
     * @param annotation the annotation's type
     * @return its values, or empty when it is not written there
     */
    default Optional<Values> annotation(@NonNull Class<? extends Annotation> annotation) {
      return annotations().stream().filter(each -> each.type().isExactly(annotation)).findFirst();
    }

    /**
     * Whether an annotation is written on it.
     *
     * @param annotation the annotation's type
     * @return true when it is
     */
    default boolean has(@NonNull Class<? extends Annotation> annotation) {
      return annotation(annotation).isPresent();
    }

    /**
     * Returns the types of the annotations written on it.
     *
     * @return the annotations' types, in the order they are written
     */
    default List<Type> annotated() {
      return annotations().stream().map(Values::type).toList();
    }

    /**
     * Returns the annotations written on it whose own type carries a
     * meta-annotation, such as every hook on a method.
     *
     * @param meta the meta-annotation
     * @return the annotations' types, in the order they are written, empty
     *         when none carries it
     */
    default List<Type> marked(@NonNull Class<? extends Annotation> meta) {
      return annotated().stream().filter(type -> type.has(meta)).toList();
    }
  }

  /**
   * A type, a method or a record component written in a module, with the
   * annotations written on it, as a reader sees it.
   */
  public interface Element extends Annotated {

    /**
     * Returns its simple name.
     *
     * @return the name, such as {@code Archives}
     */
    @NonNull
    String name();

    /**
     * Returns every {@code @Applies} written on it, those repeated read from
     * the container the compiler writes them in.
     *
     * @return the declarations, in the order they are written, empty when it
     *         has none
     */
    default List<Values> applies() {
      return Stream.concat(annotation(Applies.class).stream(), annotation(Applies.List.class).stream()
          .flatMap(list -> list.annotations("value").stream()))
          .toList();
    }
  }

  /**
   * One declared type as a reader sees it, by name: the processor's from the
   * compiler's model, the registry's from reflection.
   */
  public interface Type extends Element {

    /**
     * Returns its name within the types enclosing it.
     *
     * @return the name, such as {@code Addon.Addons.Archives}
     */
    @NonNull
    String display();

    /**
     * Names one of its members as a refusal names it: after its own name and
     * a dot, such as {@code Java.operators}.
     *
     * @param member the method, component or nested type
     * @return the member's name within the types enclosing it
     */
    default String display(@NonNull Element member) {
      return String.format("%s.%s", display(), member.name());
    }

    /**
     * Returns its canonical name.
     *
     * @return the name, such as
     *         {@code acme.content.Addon.Addons.Archives}
     */
    @NonNull
    String qualified();

    /**
     * Returns its binary name, the one a class loader loads it by.
     *
     * @return the name, such as
     *         {@code acme.content.Addon$Addons$Archives}
     */
    @NonNull
    String binary();

    /**
     * Returns the type it is written in.
     *
     * @return the enclosing type, or empty for a top-level type
     */
    @NonNull
    Optional<Type> enclosing();

    /**
     * Returns the types it extends directly, as written, with their type
     * arguments and the annotations written on them: its superclass, unless
     * that is {@code Object}, then its interfaces, in order.
     *
     * @return the types, empty when it extends none but {@code Object}
     */
    @NonNull
    List<Use> extended();

    /**
     * Returns the types it extends directly, without {@code Object}.
     *
     * @return the supertypes, in the order {@link #extended()} gives them
     */
    default List<Type> supertypes() {
      return extended().stream().map(Use::type).flatMap(Optional::stream).toList();
    }

    /**
     * Returns the types written in it.
     *
     * @return the nested types
     */
    @NonNull
    List<Type> nested();

    /**
     * Returns the methods written in it, those the compiler adds left out, by
     * name.
     *
     * @return the methods
     */
    @NonNull
    List<Method> methods();

    /**
     * Returns its record components, in order.
     *
     * @return the components, empty when it is no record
     */
    @NonNull
    List<Component> components();

    /**
     * Returns its record components carrying {@code @Parameter}: the fields
     * users set, the others coming from a parameter's default.
     *
     * @return the fields, in order, empty when it is no record or marks none
     */
    default List<Component> fields() {
      return components().stream()
          .filter(component -> component.has(cat.tabbie.sdk.metatabbie.Parameter.class))
          .toList();
    }

    /**
     * Whether it is a record.
     *
     * @return true when it is
     */
    boolean record();

    /**
     * Whether tabbie can call one of its methods on it: a record's public
     * instance method, or an interface's default method.
     *
     * @param method the method
     * @return true when tabbie can call it
     */
    default boolean calls(@NonNull Method method) {
      return record() ? method.instance() && method.exposed() : method.defaulted();
    }

    /**
     * Whether it is an interface, an annotation's included.
     *
     * @return true when it is
     */
    boolean interfaced();

    /**
     * Whether it declares no methods, fields or nested types.
     *
     * @return true when its body is empty
     */
    boolean empty();

    /**
     * Returns its lineage: itself, then each type it extends, nearest first,
     * each once, however many ways it is reached. A type's supertypes come in
     * the order {@link #extended()} gives them, before any of theirs.
     *
     * @return the types, itself first
     */
    default List<Type> lineage() {
      List<Type> found = new ArrayList<>();
      Set<String> seen = new HashSet<>();
      Deque<Type> pending = new ArrayDeque<>(List.of(this));
      while (!pending.isEmpty()) {
        Type next = pending.removeFirst();
        if (seen.add(next.qualified())) {
          found.add(next);
          pending.addAll(next.supertypes());
        }
      }
      return List.copyOf(found);
    }

    /**
     * Whether it is, or extends, a type the SDK or the JDK declares.
     *
     * @param type the type
     * @return true when it is the type or a subtype of it
     */
    default boolean is(@NonNull Class<?> type) {
      return lineage().stream().anyMatch(each -> each.isExactly(type));
    }

    /**
     * Whether it is, or extends, another type as a reader sees it.
     *
     * @param other the other type
     * @return true when it is the other or a subtype of it
     */
    default boolean is(@NonNull Type other) {
      return lineage().stream().anyMatch(each -> each.qualified().equals(other.qualified()));
    }

    /**
     * Returns the outermost type it is written in.
     *
     * @return that type, itself when it is top-level
     */
    default Type outermost() {
      return enclosing().map(Type::outermost).orElse(this);
    }

    /**
     * Whether it is exactly a type, not a subtype of it.
     *
     * @param type the type
     * @return true when it is that type itself
     */
    default boolean isExactly(@NonNull Class<?> type) {
      return qualified().equals(type.getCanonicalName());
    }
  }

  /**
   * One method written in a declared type, as a reader sees it.
   */
  public interface Method extends Element {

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
     * Whether it is a default method of an interface: an instance method with
     * a body.
     *
     * @return true when it is
     */
    boolean defaulted();

    /**
     * Whether it is abstract: a method with no body.
     *
     * @return true when it is
     */
    boolean abstracted();

    /**
     * Whether it is public.
     *
     * @return true when it is
     */
    boolean exposed();

    /**
     * Whether it is an instance method, rather than a static one.
     *
     * @return true when it is
     */
    boolean instance();

    /**
     * Whether it is a moment: it carries a mark marked {@link Hook @Hook} or
     * {@link Verb @Verb}, so tabbie calls it at that moment.
     *
     * @return true when it is
     */
    default boolean moment() {
      return !marked(Hook.class).isEmpty() || !marked(Verb.class).isEmpty();
    }
  }

  /**
   * One record component, as a reader sees it.
   *
   * @param name        its name
   * @param type        its type, as written
   * @param annotations the annotations written on it, in order
   */
  public record Component(@NonNull String name, @NonNull Use type, @NonNull List<Values> annotations)
      implements Element {

    /**
     * Copies the annotations.
     */
    public Component {
      annotations = List.copyOf(annotations);
    }
  }

  /**
   * An annotation's values, by element name, with defaults.
   */
  public interface Values {

    /**
     * Returns the annotation's own type.
     *
     * @return the type, as a reader sees it
     */
    @NonNull
    Type type();

    /**
     * Returns an element's values as text: a string as it is, an enum
     * constant by its name, a class by its canonical name.
     *
     * @param key the element's name
     * @return its values, one for a single value, empty when it has none
     */
    @NonNull
    List<String> strings(@NonNull String key);

    /**
     * Returns the types an element's class values name.
     *
     * @param key the element's name
     * @return the types, empty when it names none
     */
    @NonNull
    List<Type> types(@NonNull String key);

    /**
     * Returns the annotations an element's values are, such as those a
     * container for a repeated annotation holds.
     *
     * @param key the element's name
     * @return their values, empty when it holds none
     */
    @NonNull
    List<Values> annotations(@NonNull String key);

    /**
     * Returns an element's first value as text.
     *
     * @param key the element's name
     * @return the value, or empty when it has none or it is empty text, which
     *         the SDK's annotations default to for none
     */
    default Optional<String> string(@NonNull String key) {
      return strings(key).stream().findFirst().filter(value -> !value.isEmpty());
    }
  }

  /**
   * A type as written where it is used, with the annotations written on it,
   * such as {@code @NonNull World}.
   */
  public interface Use extends Annotated {

    /**
     * Returns the type's canonical name.
     *
     * @return the name
     */
    @NonNull
    String qualified();

    /**
     * Returns the type, as a reader sees it.
     *
     * @return the type, or empty for a type variable or primitive
     */
    @NonNull
    Optional<Type> type();

    /**
     * Returns its type arguments, as written.
     *
     * @return the arguments, empty when it has none
     */
    @NonNull
    List<Use> arguments();

    /**
     * Whether it is written as exactly a type the SDK or the JDK declares,
     * {@code void} and the primitives included.
     *
     * @param type the type
     * @return true when it is written as that type
     */
    default boolean is(@NonNull Class<?> type) {
      return qualified().equals(type.getCanonicalName());
    }

    /**
     * Names it as a box names it: a primitive by its wrapper.
     *
     * @return the canonical name, such as {@code java.lang.Integer} for
     *         {@code int}, and its own for any other type
     */
    default String boxed() {
      Class<?> primitive = Class.forPrimitiveName(qualified());
      return primitive == null ? qualified() : MethodType.methodType(primitive).wrap().returnType().getCanonicalName();
    }

    /**
     * Whether it is a type a parameter, or a record's field, can be: a
     * string, a number, a boolean or an enum; a patch, referring to one the
     * Cat holds by its name; a record with one field users set, anywhere its
     * field can be; a bundle, but within none; or, outside a file, a list of
     * those.
     *
     * @param file   whether it is kept in a file, which keeps no lists
     * @param within whether it is a record's field, which holds no bundle
     * @return true when it can be
     */
    default boolean worded(boolean file, boolean within) {
      if (plain() || reference()) {
        return true;
      }
      if (is(List.class)) {
        return !file && arguments().size() == 1 && arguments().getFirst().worded(false, within);
      }
      Optional<Type> record = type().filter(Type::record);
      if (record.isPresent() && record.get().fields().size() == 1) {
        Use lone = record.get().fields().getFirst().type();
        return lone.plain() || !file && lone.is(List.class) && lone.arguments().size() == 1
            && lone.arguments().getFirst().plain();
      }
      return !within && record.isPresent();
    }

    /**
     * Whether it refers to one of the patches a Cat holds: its type is a
     * {@link cat.tabbie.sdk.metatabbie.Patch patch}, kept as that one's name.
     *
     * @return true when it is
     */
    default boolean reference() {
      return type().filter(each -> each.is(cat.tabbie.sdk.metatabbie.Patch.class)
          && !each.isExactly(cat.tabbie.sdk.metatabbie.Patch.class)).isPresent();
    }

    /**
     * Whether it refers to patches a Cat holds: a patch, or a list of one.
     *
     * @return true when it does
     */
    default boolean references() {
      return reference() || is(List.class) && arguments().size() == 1 && arguments().getFirst().reference();
    }

    /**
     * Whether it is a string, a number, a boolean or an enum.
     *
     * @return true when it is
     */
    default boolean plain() {
      return cat.tabbie.sdk.metatabbie.Parameter.TYPES.stream().anyMatch(this::is)
          || type().filter(each -> each.is(Enum.class)).isPresent();
    }

    /**
     * Whether it is a number a parameter can be: one of the parameters'
     * types whose box is a {@link Number}.
     *
     * @return true when it is
     */
    default boolean numeric() {
      return cat.tabbie.sdk.metatabbie.Parameter.TYPES.stream()
          .filter(type -> Number.class.isAssignableFrom(MethodType.methodType(type).wrap().returnType()))
          .anyMatch(this::is);
    }
  }

  /**
   * Reads a loaded type as a declaration, as the registry does.
   *
   * @param type the type, as loaded
   * @return its declaration
   */
  public static Declaration of(@NonNull Class<?> type) {
    return new Declaration(new Loaded(type));
  }
}
