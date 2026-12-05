package cat.tabbie.sdk.registry;

import java.lang.annotation.Annotation;
import java.lang.invoke.MethodType;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import cat.tabbie.sdk.metatabbie.Coat;
import cat.tabbie.sdk.metatabbie.Collar;
import cat.tabbie.sdk.metatabbie.Home;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.moment.Change;
import cat.tabbie.sdk.shape.Layout;
import cat.tabbie.sdk.shape.Untracked;
import cat.tabbie.sdk.target.Applies;
import lombok.NonNull;

/**
 * How one declared type is read, worked out once for both readers: the
 * processor while a module compiles, and the registry when it loads one. Each
 * reader adapts what it sees to a {@link Type}, and what every declaration may
 * say is written here: its parameters, the records it keeps and where, its
 * outfits, and when it applies. How a shape is laid out is {@link Layout}'s.
 * The {@link Rule rules} read declarations too, so both readers refuse the same
 * declarations with the same messages.
 *
 * <p>
 * A declaration is not a place in a Cat: a shape's path may hold
 * {@code %s}, so it has no address, and it holds no state. Binding a shape's
 * declaration to a Cat, with each {@code %s} filled in, gives its nodes.
 *
 * @param type the declared type, as a reader sees it
 */
public record Declaration(@NonNull Type type) {

  /**
   * Where a record Tabbie keeps is kept, or a type's parameters.
   */
  public enum Place {

    /**
     * On the Coat: a record declared in a distribution, or the parameters of
     * a distribution or of a shape of the Cat's.
     */
    COAT,

    /**
     * On each Collar: a record declared in a Collar kind, or marked
     * {@code @Collared}, or the parameters of a Collar kind or of a shape in
     * one.
     */
    COLLAR,

    /**
     * Aside, in the Bed: a record marked {@code @Untracked}.
     */
    BED,

    /**
     * In Home, once for every Cat: a record marked {@code @Home}.
     */
    HOME
  }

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
     * Returns its canonical name.
     *
     * @return the name, such as
     *         {@code acme.content.Addon.Addons.Archives}
     */
    @NonNull
    String qualified();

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
     * Whether it declares no methods, fields or nested types.
     *
     * @return true when its body is empty
     */
    boolean empty();

    /**
     * Whether it is, or extends, a type the SDK or the JDK declares.
     *
     * @param type the type
     * @return true when it is the type or a subtype of it
     */
    default boolean is(@NonNull Class<?> type) {
      return descends(type.getCanonicalName());
    }

    /**
     * Whether it is, or extends, another type as a reader sees it.
     *
     * @param other the other type
     * @return true when it is the other or a subtype of it
     */
    default boolean is(@NonNull Type other) {
      return descends(other.qualified());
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

    /**
     * Whether it is, or extends, a type by its canonical name, walking what it
     * extends.
     *
     * @param qualified the type's canonical name
     * @return true when it is the type or a subtype of it
     */
    private boolean descends(String qualified) {
      Deque<Type> pending = new ArrayDeque<>(List.of(this));
      Set<String> seen = new HashSet<>();
      while (!pending.isEmpty()) {
        Type next = pending.removeFirst();
        if (next.qualified().equals(qualified)) {
          return true;
        }
        if (seen.add(next.qualified())) {
          pending.addAll(next.supertypes());
        }
      }
      return false;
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
     * Returns its Javadoc's description, as one line: what a guard says when
     * it refuses. The processor reads it from the source, and the registry
     * from the module's statements, which the processor writes.
     *
     * @return the description, or empty when it has none
     */
    @NonNull
    Optional<String> statement();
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

    /**
     * Returns the key its {@code @Parameter} names, or its name when that
     * names none.
     *
     * @return the key, or empty when it carries none
     */
    public Optional<String> key() {
      return annotation(cat.tabbie.sdk.metatabbie.Parameter.class)
          .map(written -> written.string("value").orElse(name));
    }
  }

  /**
   * A parameter as declared: the method or record field carrying
   * {@code @Parameter}, with its key, type and bounds.
   *
   * @param name the method's or field's name
   * @param key  the key it names, its name when it names none
   * @param type its type, as written
   * @param min  its lower bound, negative infinity for none
   * @param max  its upper bound, positive infinity for none
   */
  public record Parameter(@NonNull String name, @NonNull String key, @NonNull Use type, double min, double max) {

    /**
     * Reads a {@code @Parameter} as written on a method or a record's field.
     *
     * @param name    the method's or field's name
     * @param type    its type, as written
     * @param written the annotation's values
     * @return the parameter
     */
    public static Parameter of(@NonNull String name, @NonNull Use type, @NonNull Values written) {
      return new Parameter(name, written.string("value").orElse(name), type,
          written.strings("min").stream().findFirst().map(Double::parseDouble).orElse(Double.NEGATIVE_INFINITY),
          written.strings("max").stream().findFirst().map(Double::parseDouble).orElse(Double.POSITIVE_INFINITY));
    }

    /**
     * Returns the field standing for it, when its type is a record with one
     * field users set: kept under this parameter's key, with its own bounds,
     * such as a port's number from 1 to 65535.
     *
     * @return the field, or empty when its type is no such record
     */
    public Optional<Parameter> lone() {
      return type.type()
          .map(Type::fields)
          .filter(fields -> fields.size() == 1)
          .map(List::getFirst)
          .map(field -> Parameter.of(field.name(), field.type(),
              field.annotation(cat.tabbie.sdk.metatabbie.Parameter.class).orElseThrow()));
    }

    /**
     * Whether it names a bound.
     *
     * @return true when its lower or upper bound is not open
     */
    public boolean bounded() {
      return min != Double.NEGATIVE_INFINITY || max != Double.POSITIVE_INFINITY;
    }

    /**
     * Describes its bounds as a message names them.
     *
     * @return such as {@code from 1 to 20}, {@code 1 or more},
     *         {@code 20 or less} or {@code any value}
     */
    public String bounds() {
      if (min != Double.NEGATIVE_INFINITY && max != Double.POSITIVE_INFINITY) {
        return String.format("from %s to %s", shown(min), shown(max));
      }
      if (min != Double.NEGATIVE_INFINITY) {
        return String.format("%s or more", shown(min));
      }
      return max != Double.POSITIVE_INFINITY ? String.format("%s or less", shown(max)) : "any value";
    }

    /**
     * Writes a bound as a message shows it: a whole number without a
     * fraction.
     *
     * @param bound the bound
     * @return the bound as text
     */
    private static String shown(double bound) {
      return bound == Math.rint(bound) && Math.abs(bound) < 1e15 ? String.valueOf((long) bound) : String.valueOf(bound);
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
   * such as {@code @Collared World}.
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
     * string, a number, a boolean or an enum; a record with one field users
     * set, anywhere its field can be; a bundle, but within none; or, outside
     * a file, a list of those.
     *
     * @param file   whether it is kept in a file, which keeps no lists
     * @param within whether it is a record's field, which holds no bundle
     * @return true when it can be
     */
    default boolean worded(boolean file, boolean within) {
      if (plain()) {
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
   * Whether it is a record Tabbie keeps.
   *
   * @return true when it is a {@link Metatabbie} record
   */
  public boolean metatabbie() {
    return type.record() && type.is(Metatabbie.class);
  }

  /**
   * Returns the parameters it declares itself: each of its methods carrying
   * {@code @Parameter}, but its change methods, which name the parameter they
   * watch. A record declares none, since a record's fields are its
   * components.
   *
   * @return the parameters, by method name, empty when it declares none
   */
  public List<Parameter> parameters() {
    if (type.record()) {
      return List.of();
    }
    return type.methods().stream()
        .filter(method -> !method.has(Change.After.class))
        .flatMap(method -> method.annotation(cat.tabbie.sdk.metatabbie.Parameter.class)
            .map(written -> Parameter.of(method.name(), method.returns(), written))
            .stream())
        .toList();
  }

  /**
   * Returns the parameters the types it extends declare, nearest first, each
   * once by its method's name.
   *
   * @return the parameters, empty when what it extends declares none
   */
  public List<Parameter> inherited() {
    Map<String, Parameter> found = new LinkedHashMap<>();
    supertypes().forEach(each -> Stream.concat(each.parameters().stream(), each.inherited().stream())
        .forEach(parameter -> found.putIfAbsent(parameter.name(), parameter)));
    return List.copyOf(found.values());
  }

  /**
   * Whether it keeps something on a Cat: it is a record Tabbie keeps, or it
   * declares parameters.
   *
   * @return true when it does
   */
  public boolean keeps() {
    return metatabbie() || !parameters().isEmpty();
  }

  /**
   * Whether it is a distribution's outfit.
   *
   * @return true when it is a {@link Coat.Outfit}
   */
  public boolean outfit() {
    return type.is(Coat.Outfit.class) && !type.isExactly(Coat.Outfit.class);
  }

  /**
   * Returns the key what it keeps is kept under: its owner's registered
   * identifier, then, unless it is its own owner, a slash and its simple name
   * in kebab case. Its owner is the outermost registered type it is, or is
   * written in. A redefinition's parameters are kept with those of the type
   * it redefines, under that type's key.
   *
   * @return the key, such as {@code acme:base/settings},
   *         or empty when it keeps nothing, or no registered type is around it
   */
  public Optional<String> key() {
    if (!keeps()) {
      return Optional.empty();
    }
    Declaration holder = metatabbie() ? this : holder();
    Optional<Type> owner = Optional.empty();
    for (Optional<Type> each = Optional.of(holder.type); each.isPresent(); each = each.get().enclosing()) {
      if (each.get().annotation(Registered.class).flatMap(registered -> registered.string("value")).isPresent()) {
        owner = each;
      }
    }
    return owner.map(found -> {
      String id = found.annotation(Registered.class).flatMap(registered -> registered.string("value")).orElseThrow();
      return found.qualified().equals(holder.type.qualified())
          ? id
          : String.format("%s/%s", id, holder.type.name()
              .replaceAll("([a-z0-9])([A-Z])", "$1-$2")
              .toLowerCase(Locale.ROOT));
    });
  }

  /**
   * Returns where what it keeps is kept: a record aside in the Bed when it is
   * {@code @Untracked}; on each Collar when it, or the type whose parameters
   * a redefinition shares, is a Collar kind, is declared in one, or is marked
   * {@code @Collared}; and otherwise on the Coat.
   *
   * @return the place, or empty when it keeps nothing
   */
  public Optional<Place> place() {
    if (!keeps()) {
      return Optional.empty();
    }
    if (metatabbie() && type.has(Untracked.class)) {
      return Optional.of(Place.BED);
    }
    if (metatabbie() && type.has(Home.class)) {
      return Optional.of(Place.HOME);
    }
    Declaration holder = metatabbie() ? this : holder();
    Layout laid = new Layout(holder);
    return Optional.of(holder.type.is(Collar.class) || laid.collared() || laid.collarAround().isPresent()
        ? Place.COLLAR
        : Place.COAT);
  }

  /**
   * Whether its parameters are kept in the record of a type it redefines,
   * rather than in one of its own.
   *
   * @return true when it declares parameters and redefines a type that
   *         declares or inherits some
   */
  public boolean shared() {
    return !metatabbie() && !parameters().isEmpty() && !holder().type.qualified().equals(type.qualified());
  }

  /**
   * Returns the declaration whose record its parameters are kept in: for a
   * redefinition, that of the type it redefines that declares or inherits
   * parameters, and otherwise itself.
   *
   * @return the declaration holding its parameters
   */
  private Declaration holder() {
    return new Layout(this).redefines().stream()
        .map(Layout::declaration)
        .filter(each -> !each.parameters().isEmpty() || !each.inherited().isEmpty())
        .findFirst()
        .map(Declaration::holder)
        .orElse(this);
  }

  /**
   * Returns the outfits declared directly in it, by name, so both readers
   * list them alike.
   *
   * @return the outfits, empty when it declares none
   */
  public List<Declaration> outfits() {
    return type.nested().stream()
        .map(Declaration::new)
        .filter(Declaration::outfit)
        .sorted(Comparator.comparing(each -> each.type().name()))
        .toList();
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

  /**
   * Returns the types it extends directly.
   *
   * @return the supertypes, as declarations
   */
  public List<Declaration> supertypes() {
    return type.supertypes().stream().map(Declaration::new).toList();
  }

  /**
   * Returns the first version its own {@code @Applies} applies at.
   *
   * @return the version, or empty when it names none
   */
  public Optional<String> since() {
    return type.annotation(Applies.class).flatMap(each -> each.string("since"));
  }

  /**
   * Returns the version its own {@code @Applies} stops applying at.
   *
   * @return the version, or empty when it names none
   */
  public Optional<String> before() {
    return type.annotation(Applies.class).flatMap(each -> each.string("before"));
  }

  /**
   * Returns the environments its own {@code @Applies} names.
   *
   * @return the environments' names, empty for every one
   */
  public List<String> environments() {
    return type.annotation(Applies.class).map(each -> each.strings("environments")).orElse(List.of());
  }
}
