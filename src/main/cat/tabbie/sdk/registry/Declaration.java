package cat.tabbie.sdk.registry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.metatabbie.Coat;
import cat.tabbie.sdk.metatabbie.Collar;
import cat.tabbie.sdk.metatabbie.Home;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.moment.Change;
import cat.tabbie.sdk.moment.Install;
import cat.tabbie.sdk.shape.Collared;
import cat.tabbie.sdk.shape.Shaped;
import cat.tabbie.sdk.shape.Tracked;
import cat.tabbie.sdk.shape.Untracked;
import cat.tabbie.sdk.target.Applies;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * How one declared type is read, worked out once for both readers: the
 * processor while a module compiles, and the registry when it loads one. Each
 * reader adapts what it sees to a {@link Type}, and everything else is written
 * here: a shape's kind, its path and what each {@code %s} in it stands for,
 * how it is one per Collar, whether it is kept, and when it applies. The
 * {@link Rules} read declarations too, so both readers refuse the same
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

  private static final String SHAPED = Shaped.class.getCanonicalName();

  private static final String COLLARED = Collared.class.getCanonicalName();

  private static final String TRACKED = Tracked.class.getCanonicalName();

  private static final String UNTRACKED = Untracked.class.getCanonicalName();

  private static final String INSTALL = Install.class.getCanonicalName();

  private static final String APPLIES = Applies.class.getCanonicalName();

  private static final String HOME = Home.class.getCanonicalName();

  private static final String CHANGE_AFTER = Change.After.class.getCanonicalName();

  private static final String APPLIES_LIST = Applies.List.class.getCanonicalName();

  private static final String EXTENSION = Form.Extension.class.getCanonicalName();

  private static final String COLLAR = Collar.class.getCanonicalName();

  private static final String DISTRIBUTION = Distribution.class.getCanonicalName();

  private static final String REGISTERED = Registered.class.getCanonicalName();

  private static final String METATABBIE = Metatabbie.class.getCanonicalName();

  private static final String PARAMETER = cat.tabbie.sdk.metatabbie.Parameter.class.getCanonicalName();

  private static final String OUTFIT = Coat.Outfit.class.getCanonicalName();

  /**
   * The four kinds of shape, by the interface each extends, and the one each
   * extends to be read in a form.
   */
  @AllArgsConstructor
  @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
  public enum Kind {

    /**
     * One file.
     */
    FILE(Shaped.File.class, Shaped.File.Of.class),

    /**
     * One folder.
     */
    FOLDER(Shaped.Folder.class, Shaped.Folder.Of.class),

    /**
     * Every file its {@code %s} matches.
     */
    FILES(Shaped.Files.class, Shaped.Files.Of.class),

    /**
     * Every folder its {@code %s} matches.
     */
    FOLDERS(Shaped.Folders.class, Shaped.Folders.Of.class);

    Class<?> type;

    Class<?> read;

    /**
     * Whether a type is one of the kinds read in a form, the {@code Of} each
     * kind nests.
     *
     * @param qualified the type's canonical name
     * @return true when it is a kind's {@code Of}
     */
    public static boolean reads(@NonNull String qualified) {
      return Stream.of(values()).anyMatch(kind -> kind.read.getCanonicalName().equals(qualified));
    }

    /**
     * Whether a shape of this kind holds many nodes.
     *
     * @return true for Files and Folders
     */
    public boolean many() {
      return this == FILES || this == FOLDERS;
    }

    /**
     * Whether a shape of this kind is a folder.
     *
     * @return true for Folder and Folders
     */
    public boolean folder() {
      return this == FOLDER || this == FOLDERS;
    }

    /**
     * Names one node of this kind.
     *
     * @return {@code folder} for Folder and Folders, {@code file} otherwise
     */
    public String noun() {
      return folder() ? "folder" : "file";
    }

    /**
     * Names the kind as an author writes it.
     *
     * @return the kind, such as {@code Shaped.Files}
     */
    public String shown() {
      return String.format("Shaped.%s", type.getSimpleName());
    }
  }

  /**
   * What a {@code %s} in a path stands for.
   */
  public enum Stands {

    /**
     * The one node there, whatever it is called.
     */
    ONE,

    /**
     * Each element's name, in a shape holding many.
     */
    EACH,

    /**
     * The Collar's name.
     */
    COLLAR
  }

  /**
   * How a place is one per Collar.
   */
  public enum Collaring {

    /**
     * Not at all: the Cat's, or its Coat's.
     */
    NONE,

    /**
     * {@code @Collared} on one node: one node per Collar.
     */
    NODE,

    /**
     * {@code @Collared} on a list: one whole list per Collar.
     */
    LIST,

    /**
     * {@code Of<@Collared F>}: each element a different Collar's.
     */
    EACH,

    /**
     * Inside a Collar or a collared shape, or redefining such a part: part of
     * each Collar as it is.
     */
    PART
  }

  /**
   * One part of a path, and what its {@code %s} stands for.
   *
   * @param text   the part as written, such as {@code %s_nether}
   * @param stands what its {@code %s} stands for, or empty for a plain name
   */
  public record Segment(@NonNull String text, @NonNull Optional<Stands> stands) {

    /**
     * Shows the part with its {@code %s} named for what it stands for.
     *
     * @return the part, such as <code>{collar}_nether</code>
     */
    public String shown() {
      return stands.map(each -> text.replace("%s", String.format("{%s}", each.name().toLowerCase(Locale.ROOT))))
          .orElse(text);
    }

    /**
     * Counts the {@code %s} in the part.
     */
    long wildcards() {
      return (text.length() - text.replace("%s", "").length()) / 2;
    }
  }

  /**
   * A path as declared: its parts in order, from the root it starts at. It
   * is not an {@link cat.tabbie.sdk.tree.Address Address}, which is exact,
   * since a part may hold {@code %s}.
   *
   * @param segments the parts, empty for the root itself
   */
  public record Path(@NonNull List<Segment> segments) {

    /**
     * The root itself.
     */
    public static final Path ROOT = new Path(List.of());

    /**
     * Copies the parts.
     */
    public Path {
      segments = List.copyOf(segments);
    }

    /**
     * Whether this is the root itself.
     *
     * @return true when the path has no parts
     */
    public boolean root() {
      return segments.isEmpty();
    }

    /**
     * Shows the path with each {@code %s} named for what it stands for.
     *
     * @return the path, such as <code>{collar}_nether/DIM-1</code>, or
     *         {@code /} for the root
     */
    public String shown() {
      return root() ? "/" : String.join("/", segments.stream().map(Segment::shown).toList());
    }
  }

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
   * Whether a declaration is kept, and why: what decided it when the
   * declaration itself says nothing.
   *
   * @param kept whether it is kept
   * @param why  what decided it, as a clause, such as
   *             {@code it's inside World, which is a Collar}
   */
  record Kept(boolean kept, @NonNull String why) {
  }

  /**
   * A type or a method written in a module, with the annotations written on
   * it, as a reader sees it.
   */
  public interface Element {

    /**
     * Returns its simple name.
     *
     * @return the name, such as {@code Jars}
     */
    @NonNull
    String name();

    /**
     * Returns the annotations written on it, by canonical name.
     *
     * @return the annotations' names
     */
    @NonNull
    List<String> annotations();

    /**
     * Returns one annotation written on it.
     *
     * @param annotation the annotation's canonical name
     * @return its values, or empty when it is not written there
     */
    @NonNull
    Optional<Values> annotation(@NonNull String annotation);

    /**
     * Whether an annotation is written on it.
     *
     * @param annotation the annotation's canonical name
     * @return true when it is
     */
    default boolean has(@NonNull String annotation) {
      return annotation(annotation).isPresent();
    }

    /**
     * Returns every {@code @Applies} written on it, those repeated read from
     * the container the compiler writes them in.
     *
     * @return the declarations, in the order they are written, empty when it
     *         has none
     */
    default List<Values> applies() {
      return Stream.concat(annotation(APPLIES).stream(), annotation(APPLIES_LIST).stream()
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
     * @return the name, such as {@code Plugin.Plugins.Jars}
     */
    @NonNull
    String display();

    /**
     * Returns its canonical name.
     *
     * @return the name, such as
     *         {@code cat.tabbie.minecraft.content.Plugin.Plugins.Jars}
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
     * Returns the types it extends directly, without {@code Object}.
     *
     * @return the supertypes
     */
    @NonNull
    List<Type> supertypes();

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
     * Returns {@code F} in the {@code Of<F>} it extends itself, as written.
     *
     * @return the type argument, or empty when it extends no {@code Of}
     */
    @NonNull
    Optional<Use> of();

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
      return components().stream().filter(component -> component.parameter().isPresent()).toList();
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
     * Whether it is, or extends, a type.
     *
     * @param qualified the type's canonical name
     * @return true when it is the type or a subtype of it
     */
    default boolean is(@NonNull String qualified) {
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
   * @param name      its name
   * @param type      its type, as written
   * @param parameter the {@code @Parameter} written on it, or empty when none
   *                  is
   */
  public record Component(@NonNull String name, @NonNull Use type, @NonNull Optional<Values> parameter) {

    /**
     * Returns the key its {@code @Parameter} names, or its name when that
     * names none.
     *
     * @return the key, or empty when it carries none
     */
    public Optional<String> key() {
      return parameter.map(written -> written.string("value").orElse(name));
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
          .map(field -> Parameter.of(field.name(), field.type(), field.parameter().orElseThrow()));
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
   * A type as written where it is used, such as {@code @Collared World}.
   */
  public interface Use {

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
     * Whether {@code @Collared} is written on it.
     *
     * @return true when it is
     */
    boolean collared();

    /**
     * Returns its type arguments, as written.
     *
     * @return the arguments, empty when it has none
     */
    @NonNull
    List<Use> arguments();
  }

  /**
   * Returns its kind.
   *
   * @return the kind of shape it is, or empty when it is no shape
   */
  public Optional<Kind> kind() {
    return Stream.of(Kind.values()).filter(kind -> type.is(kind.type.getCanonicalName())).findFirst();
  }

  /**
   * Whether it holds many nodes.
   *
   * @return true for Files and Folders
   */
  public boolean many() {
    return kind().filter(Kind::many).isPresent();
  }

  /**
   * Whether it, or a type within it, is laid out or worn: a shape, a type
   * marked {@code @Shaped} or {@code @Install}, or an outfit.
   *
   * @return true when it or a type within it is
   */
  public boolean laid() {
    return kind().isPresent() || type.has(SHAPED) || installed() || outfit()
        || type.nested().stream().map(Declaration::new).anyMatch(Declaration::laid);
  }

  /**
   * Whether {@code @Install} is written on it: the lock's files for its owner
   * go here.
   *
   * @return true when it is
   */
  public boolean installed() {
    return type.has(INSTALL);
  }

  /**
   * Whether it is kept: its own {@code @Tracked} or {@code @Untracked}, else
   * what is around it. Tracking is declared only, like {@code git add}.
   *
   * @return true when it is kept
   */
  public boolean tracked() {
    return type.has(TRACKED) || !type.has(UNTRACKED) && around().kept();
  }

  /**
   * Whether it is a record Tabbie keeps.
   *
   * @return true when it is a {@link Metatabbie} record
   */
  public boolean metatabbie() {
    return type.record() && type.is(METATABBIE);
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
        .filter(method -> !method.has(CHANGE_AFTER))
        .flatMap(method -> method.annotation(PARAMETER)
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
    return type.is(OUTFIT) && !type.qualified().equals(OUTFIT);
  }

  /**
   * Returns the key what it keeps is kept under: its owner's registered
   * identifier, then, unless it is its own owner, a slash and its simple name
   * in kebab case. Its owner is the outermost registered type it is, or is
   * written in. A redefinition's parameters are kept with those of the type
   * it redefines, under that type's key.
   *
   * @return the key, such as {@code minecraft-java:base/server-properties},
   *         or empty when it keeps nothing, or no registered type is around it
   */
  public Optional<String> key() {
    if (!keeps()) {
      return Optional.empty();
    }
    Declaration holder = metatabbie() ? this : holder();
    Optional<Type> owner = Optional.empty();
    for (Optional<Type> each = Optional.of(holder.type); each.isPresent(); each = each.get().enclosing()) {
      if (each.get().annotation(REGISTERED).flatMap(registered -> registered.string("value")).isPresent()) {
        owner = each;
      }
    }
    return owner.map(found -> {
      String id = found.annotation(REGISTERED).flatMap(registered -> registered.string("value")).orElseThrow();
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
    if (metatabbie() && type.has(UNTRACKED)) {
      return Optional.of(Place.BED);
    }
    if (metatabbie() && type.has(HOME)) {
      return Optional.of(Place.HOME);
    }
    Declaration holder = metatabbie() ? this : holder();
    return Optional.of(holder.type.is(COLLAR) || holder.collared() || holder.collarAround().isPresent()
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
   */
  private Declaration holder() {
    return redefines().stream()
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
   * Returns how it is one per Collar.
   *
   * @return how, {@link Collaring#NONE} when it is the Cat's
   */
  public Collaring collaring() {
    if (collaredInLineage()) {
      return many() ? Collaring.LIST : Collaring.NODE;
    }
    if (eachCollared()) {
      return Collaring.EACH;
    }
    return partOfCollar() || collaredAround().isPresent() ? Collaring.PART : Collaring.NONE;
  }

  /**
   * Returns the Collar it is laid out inside.
   *
   * @return the Collar, or empty when it is inside none
   */
  public Optional<Declaration> collarAround() {
    return outer(Declaration::collar);
  }

  /**
   * Returns its whole path from its root: the path of the shape it is laid
   * out inside, then its own; for a redefinition keeping its path, the
   * redefined shape's.
   *
   * @return the path from its root, the Cat's or its Collar's
   */
  public Path located() {
    Path own = path();
    if (own.root()) {
      return redefines().stream().findFirst().map(Declaration::located).orElse(Path.ROOT);
    }
    List<Segment> all = new ArrayList<>(parent().map(Declaration::located).orElse(Path.ROOT).segments());
    all.addAll(own.segments());
    return new Path(all);
  }

  /**
   * Returns the type it reads: {@code F} in its own {@code Of<F>}, or in that
   * of a shape it redefines.
   *
   * @return the form or Collar, or empty when it reads none
   */
  public Optional<Type> form() {
    return type.of().flatMap(Use::type)
        .or(() -> supertypes().stream().map(Declaration::form).flatMap(Optional::stream).findFirst());
  }

  /**
   * Returns the extensions its form reads, the one Tabbie writes first.
   *
   * @return the extensions, empty when its form names none
   */
  public List<String> extensions() {
    return form().flatMap(each -> each.annotation(EXTENSION)).map(each -> each.strings("value")).orElse(List.of());
  }

  /**
   * Returns the extension its file has: its own strict one, a redefined
   * shape's, or its form's first.
   *
   * @return the extension without its dot, or empty when it has none
   */
  public Optional<String> extension() {
    return strict()
        .or(() -> redefines().stream().map(Declaration::extension).flatMap(Optional::stream).findFirst())
        .or(() -> extensions().stream().findFirst());
  }

  /**
   * Returns the first version its own {@code @Applies} applies at.
   *
   * @return the version, or empty when it names none
   */
  public Optional<String> since() {
    return type.annotation(APPLIES).flatMap(each -> each.string("since"));
  }

  /**
   * Returns the version its own {@code @Applies} stops applying at.
   *
   * @return the version, or empty when it names none
   */
  public Optional<String> before() {
    return type.annotation(APPLIES).flatMap(each -> each.string("before"));
  }

  /**
   * Returns the environments its own {@code @Applies} names.
   *
   * @return the environments' names, empty for every one
   */
  public List<String> environments() {
    return type.annotation(APPLIES).map(each -> each.strings("environments")).orElse(List.of());
  }

  /**
   * Shows what it is, where, and how it is kept, in one line, the same
   * whichever reader read it, such as
   * {@code Plugin.Plugins.Jars | files | plugins/{each}.jar | none | installed}.
   *
   * @return the summary
   */
  public String summary() {
    List<String> parts = new ArrayList<>();
    parts.add(type.display());
    parts.add(kind().map(each -> each.name().toLowerCase(Locale.ROOT)).orElse("-"));
    String where = located().shown();
    parts.add(kind().filter(each -> !each.folder()).flatMap(each -> extension())
        .filter(each -> !located().root())
        .map(extension -> String.format("%s.%s", where, extension))
        .orElse(where));
    parts.add(collaring().name().toLowerCase(Locale.ROOT));
    parts.add(installed() ? "installed" : tracked() ? "kept" : "scratch");
    List<String> applies = new ArrayList<>();
    since().ifPresent(version -> applies.add(String.format("since %s", version)));
    before().ifPresent(version -> applies.add(String.format("before %s", version)));
    environments().forEach(each -> applies.add(each.toLowerCase(Locale.ROOT)));
    if (!applies.isEmpty()) {
      parts.add(String.join(", ", applies));
    }
    return String.join(" | ", parts);
  }

  /**
   * Whether {@code @Shaped} is written on it, with a path or bare.
   */
  boolean marked() {
    return type.has(SHAPED);
  }

  /**
   * Returns its own path as written, empty when it keeps the path of the
   * shape it redefines.
   */
  List<String> written() {
    return type.annotation(SHAPED).map(each -> each.strings("value")).orElse(List.of());
  }

  /**
   * Returns the strict extension its own {@code @Shaped} asks for.
   */
  Optional<String> strict() {
    return type.annotation(SHAPED).flatMap(each -> each.string("extension"));
  }

  /**
   * Whether it has a path: its own, or one it keeps from a shape it
   * redefines.
   */
  boolean placed() {
    return !written().isEmpty() || supertypes().stream().anyMatch(Declaration::placed);
  }

  /**
   * Returns the types it extends directly.
   */
  List<Declaration> supertypes() {
    return type.supertypes().stream().map(Declaration::new).toList();
  }

  /**
   * Returns the shapes it redefines: the ones it extends that have a path.
   */
  List<Declaration> redefines() {
    return supertypes().stream().filter(Declaration::placed).toList();
  }

  /**
   * Returns the type it is laid out inside: the one {@code @Shaped(in)} names,
   * or else the one it is written in.
   */
  Optional<Declaration> enclosing() {
    Optional<Type> in = type.annotation(SHAPED)
        .flatMap(each -> each.types("in").stream().findFirst())
        .filter(each -> !each.qualified().equals(SHAPED));
    return in.or(type::enclosing).map(Declaration::new);
  }

  /**
   * Returns the shape whose path its own continues: the shape it is laid out
   * inside. A registered type, a distribution among them, is a root.
   */
  Optional<Declaration> parent() {
    return enclosing().filter(each -> each.kind().isPresent() && !each.type.is(DISTRIBUTION)
        && !each.type.has(REGISTERED));
  }

  /**
   * Whether {@code @Collared} is written on it.
   */
  boolean collared() {
    return type.has(COLLARED);
  }

  /**
   * Whether {@code @Collared} is written on it or on a shape it redefines.
   */
  boolean collaredInLineage() {
    return collared() || supertypes().stream().anyMatch(Declaration::collaredInLineage);
  }

  /**
   * Whether it reads {@code Of<@Collared F>}, written on it or on a shape it
   * redefines.
   */
  boolean eachCollared() {
    return type.of().map(Use::collared)
        .orElseGet(() -> supertypes().stream().anyMatch(Declaration::eachCollared));
  }

  /**
   * Whether it is a kind of Collar.
   */
  boolean collar() {
    return type.is(COLLAR);
  }

  /**
   * Returns the collared shape it is laid out inside.
   */
  Optional<Declaration> collaredAround() {
    return outer(Declaration::collared);
  }

  /**
   * Returns what it is laid out inside that is one per Collar already: a
   * Collar, or else a collared shape.
   */
  Optional<Declaration> perCollarAround() {
    return collarAround().or(this::collaredAround);
  }

  /**
   * Whether it is a Collar's own part, or redefines one.
   */
  boolean partOfCollar() {
    return collarAround().isPresent() || redefines().stream().anyMatch(Declaration::partOfCollar);
  }

  /**
   * Whether it is one per Collar through what it extends: a Collar's part, or
   * a collared shape.
   */
  boolean oneEach() {
    return supertypes().stream().anyMatch(each -> each.partOfCollar() || each.collaredInLineage() || each.oneEach());
  }

  /**
   * Decides whether it is kept when it says nothing itself: the nearest type
   * it extends that says, else the nearest type it is laid out inside that
   * says, else kept only as part of each Collar.
   */
  Kept around() {
    Deque<Declaration> pending = new ArrayDeque<>(supertypes());
    Set<String> seen = new HashSet<>();
    while (!pending.isEmpty()) {
      Declaration next = pending.removeFirst();
      if (!seen.add(next.type.qualified())) {
        continue;
      }
      if (next.type.has(TRACKED)) {
        return new Kept(true, String.format("it extends %s, which is tracked", next.type.display()));
      }
      if (next.type.has(UNTRACKED)) {
        return new Kept(false, String.format("it extends %s, which is untracked", next.type.display()));
      }
      pending.addAll(next.supertypes());
    }
    Optional<Declaration> outer = enclosing();
    while (outer.isPresent()) {
      Declaration each = outer.get();
      String display = each.type.display();
      if (each.collar()) {
        return new Kept(true, String.format("it's inside %s, which is a Collar", display));
      }
      if (each.collared()) {
        return new Kept(true, String.format("it's inside %s, which is collared", display));
      }
      if (each.type.has(TRACKED)) {
        return new Kept(true, String.format("it's inside %s, which is tracked", display));
      }
      if (each.type.has(UNTRACKED)) {
        return new Kept(false, String.format("it's inside %s, which is untracked", display));
      }
      outer = each.enclosing();
    }
    if (collared() || oneEach() || eachCollared()) {
      return new Kept(true, "it's part of each Collar");
    }
    return new Kept(false, "nothing around it is kept");
  }

  /**
   * Returns its own path, each part saying what its {@code %s} stands for.
   * With {@code @Collared}, every {@code %s} but a list's last is the
   * Collar's name. Otherwise only the last part takes one: each element's in
   * a list (its Collar's, for {@code Of<@Collared F>}), and the one node there
   * in a File or Folder.
   */
  Path path() {
    List<String> written = written();
    int last = written.size() - 1;
    boolean collared = collaredInLineage();
    List<Segment> segments = new ArrayList<>();
    for (int index = 0; index < written.size(); index++) {
      String part = written.get(index);
      Optional<Stands> stands = Optional.empty();
      if (part.contains("%s")) {
        if (collared) {
          stands = Optional.of(!many() || index < last ? Stands.COLLAR : Stands.EACH);
        } else if (index == last) {
          stands = Optional.of(!many() ? Stands.ONE : eachCollared() ? Stands.COLLAR : Stands.EACH);
        }
      }
      segments.add(new Segment(part, stands));
    }
    return new Path(segments);
  }

  /**
   * Finds the nearest type it is laid out inside that passes a test.
   */
  private Optional<Declaration> outer(Predicate<Declaration> test) {
    Optional<Declaration> outer = enclosing();
    while (outer.isPresent()) {
      if (test.test(outer.get())) {
        return outer;
      }
      outer = outer.get().enclosing();
    }
    return Optional.empty();
  }
}
