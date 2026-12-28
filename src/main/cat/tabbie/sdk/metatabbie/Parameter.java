package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Modifier;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.code.Values;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.form.Properties;
import cat.tabbie.sdk.moment.Change;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Interpreted;
import cat.tabbie.sdk.shape.Shaped;
import lombok.NonNull;

/**
 * Says what it marks is about the parameter with this key, a value users
 * set. On a default method that takes nothing, of a shape whose file keeps
 * keys, such as {@link cat.tabbie.sdk.form.Properties}, or of a registered
 * type, it declares the parameter: the method's body gives the default, and
 * once the Cat is set, the method answers its value instead, from the patch,
 * then the Coat, then the default. In a file, the parameter is written under
 * its key before each run and read back on import; elsewhere it is kept on
 * the Coat, or on each one for a {@link Patch patch}'s.
 *
 * <p>
 * On a {@link Document document} nested in such a type, the document is the
 * parameter: it holds the value, its {@code get()}'s body gives the default,
 * and it is kept with the type around it, under the key given, or else its
 * simple name in kebab case. A type extending the document and
 * {@code Moment<Change<V>>} acts when users change it, and is handed the
 * {@link Change}.
 *
 * <p>
 * A parameter is a string, a number, a boolean or an enum, a record, or a
 * list of those or of records, outside a file. Typed with a
 * {@link Patch patch}, or a list of one, it refers to ones the Cat holds,
 * and is kept by their names, such as a server's setting naming the World
 * it runs; it has no default, since the player picks them. In a file,
 * {@link Inline @Inline} writes the patch's own parameters there too, under
 * their keys. A record's
 * fields carrying this annotation too are what users set, each one of the
 * same types but a record; its other fields come from the parameter's
 * default. A record with one such field, such as
 * {@link cat.tabbie.sdk.platform.Port}, is kept as that field, under the
 * parameter's own key. A record with more is a bundle: each field is kept
 * under its own key, and in a file, a bundle's fields are the file's keys. A
 * number may be bounded by modifiers written beside it, such as
 * {@link cat.tabbie.sdk.modifier.Min @Min} and
 * {@link cat.tabbie.sdk.modifier.Max @Max}, which refuse a default outside
 * them as the registry loads it, and each new value before core keeps it.
 *
 * <p>
 * A type extending one with parameters changes a default by overriding the
 * method, without this annotation: the key and modifiers stay the original's,
 * and a redefinition keeps its values with the original's.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.METHOD, ElementType.RECORD_COMPONENT, ElementType.TYPE })
@Ruled({ Parameter.OnDocument.class, Parameter.Unplaced.class,
    Parameter.OnKeyedShapeOrRegistered.class, Parameter.FileKeepsKeys.class,
    Parameter.HasRegisteredOwner.class, Parameter.OverrideNotRestated.class, Parameter.HasDefault.class,
    Parameter.DefaultMethodTakingNothing.class, Parameter.TypeAllowed.class, Parameter.RecordMarksFields.class,
    Parameter.LoneFieldNamesNoKey.class, Parameter.KeysUnique.class,
    Parameter.Declares.class, Parameter.Defaults.class, Document.Retains.class, Document.KeptOnce.class })
public @interface Parameter {

  /**
   * The types a parameter, or a record's field, may be besides enums,
   * records and lists.
   */
  Set<Class<?>> TYPES = Set.of(String.class, boolean.class, Boolean.class, byte.class, Byte.class, short.class,
      Short.class, int.class, Integer.class, long.class, Long.class, float.class, Float.class, double.class,
      Double.class);

  /**
   * Returns the parameter's key: in a file, the key it is written under;
   * elsewhere, the name it is kept under. Left out, it is the method's name,
   * the record field's, or a document's simple name in kebab case. A
   * record's lone field is kept under the parameter's key, so it names none.
   *
   * @return the key, such as {@code max-players}, or empty for the name
   */
  String value() default "";

  /**
   * A parameter as declared: the method, record field or document carrying
   * {@code @Parameter}, with its key and type.
   *
   * @param about the method, field or document
   * @param key   the key it names, or else its name, a document's in kebab
   *              case
   * @param type  its type, as written: what a method returns, or what a
   *              document holds
   */
  record Declared(@NonNull Element about, @NonNull String key, @NonNull Use type) implements Fact {

    /**
     * Returns the method's or field's name.
     *
     * @return the name
     */
    public String name() {
      return about.name();
    }

    /**
     * Returns a record's fields users set: its components carrying
     * {@code @Parameter}, the others coming from a parameter's default.
     *
     * @param type the type
     * @return the fields, in order, empty when it is no record or marks none
     */
    public static List<Component> fields(@NonNull Type type) {
      return type instanceof Type.Record record
          ? record.components().stream().filter(component -> component.has(Parameter.class)).toList()
          : List.of();
    }

    /**
     * Whether a type is a string, a number, a boolean or an enum.
     *
     * @param use the type, as written
     * @return true when it is
     */
    public static boolean plain(@NonNull Use use) {
      return TYPES.stream().anyMatch(use::is) || use instanceof Use.Declared declared && declared.type().is(Enum.class);
    }

    /**
     * Whether a type is a number a parameter can be: one of the parameters'
     * types whose box is a {@link Number}.
     *
     * @param use the type, as written
     * @return true when it is
     */
    public static boolean numeric(@NonNull Use use) {
      return TYPES.stream()
          .filter(type -> Number.class.isAssignableFrom(MethodType.methodType(type).wrap().returnType()))
          .anyMatch(use::is);
    }

    /**
     * Whether a type is one a parameter, or a record's field, can be: a
     * string, a number, a boolean or an enum; a patch, referring to one the
     * Cat holds by its name; a record with one field users set, anywhere its
     * field can be; a bundle, but within none; or, outside a file, a list of
     * those.
     *
     * @param use    the type, as written
     * @param file   whether it is kept in a file, which keeps no lists
     * @param within whether it is a record's field, which holds no bundle
     * @return true when it can be
     */
    public static boolean worded(@NonNull Use use, boolean file, boolean within) {
      if (plain(use) || Patch.reference(use)) {
        return true;
      }
      if (!(use instanceof Use.Declared declared)) {
        return false;
      }
      if (declared.is(List.class)) {
        return !file && declared.arguments().size() == 1 && worded(declared.arguments().getFirst(), false, within);
      }
      if (!(declared.type() instanceof Type.Record record)) {
        return false;
      }
      if (fields(record).size() == 1) {
        Use lone = fields(record).getFirst().type();
        return plain(lone) || !file && lone instanceof Use.Declared list && list.is(List.class)
            && list.arguments().size() == 1 && plain(list.arguments().getFirst());
      }
      return !within;
    }

    /**
     * Reads a {@code @Parameter} as written on a method or a record's field.
     *
     * @param about   the method or field
     * @param type    its type, as written
     * @param written the annotation's values
     * @return the parameter
     */
    public static Declared of(@NonNull Element about, @NonNull Use type, @NonNull Values written) {
      return new Declared(about, written.string("value").filter(key -> !key.isEmpty()).orElse(about instanceof Type
          ? about.name().replaceAll("([a-z0-9])([A-Z])", "$1-$2").toLowerCase(Locale.ROOT)
          : about.name()), type);
    }

    /**
     * Reads the parameter a method or a document declares, in a type that
     * isn't a record, whose fields are a record's own.
     *
     * @param element the method or document
     * @return the parameter, or empty when it declares none
     */
    public static Optional<Declared> site(@NonNull Element element) {
      if (element.parent().filter(Type.Record.class::isInstance).isPresent()) {
        return Optional.empty();
      }
      return element.annotation(Parameter.class).flatMap(written -> switch (element) {
        case Method method -> Optional.of(of(method, method.returns(), written));
        case Type type when Document.declared(type) -> type.argument(Document.class)
            .map(value -> of(type, value, written));
        default -> Optional.empty();
      });
    }

    /**
     * Returns the type it is declared in: a method's, or the type a document
     * is nested in.
     *
     * @return the type, or empty for a document nested in none
     */
    public Optional<Type> holder() {
      return about.parent().filter(Type.class::isInstance).map(Type.class::cast);
    }

    /**
     * Reads the parameters a type declares itself: each of its methods
     * carrying {@code @Parameter}, then each document nested in it that does,
     * by name, since a compiled class doesn't keep the order types are
     * written in.
     * A record declares none, since a record's fields are its components.
     *
     * @param type the type, as a reader sees it
     * @return the parameters, by name, empty when it declares none
     */
    public static List<Declared> declaredOn(@NonNull Type type) {
      if (type instanceof Type.Record) {
        return List.of();
      }
      return Stream.concat(type.methods().stream(), type.nested().stream()
          .sorted(Comparator.comparing(Type::name)))
          .flatMap(each -> site(each).stream())
          .toList();
    }

    /**
     * Reads the parameters the types a type extends declare, through its
     * {@link Type#lineage() lineage}: nearest first, each once by
     * its method's name.
     *
     * @param type the type, as a reader sees it
     * @return the parameters, empty when what it extends declares none
     */
    public static List<Declared> inheritedBy(@NonNull Type type) {
      Map<String, Declared> found = new LinkedHashMap<>();
      type.lineage().stream()
          .skip(1)
          .flatMap(each -> declaredOn(each).stream())
          .forEach(parameter -> found.putIfAbsent(parameter.name(), parameter));
      return List.copyOf(found.values());
    }

    /**
     * Describes its change as every change it is: its own, and that of each
     * field users set, when it returns a record. Core hands each to
     * {@link cat.tabbie.sdk.rule.Ordinance#judge} before it keeps the value.
     *
     * @param element the method or document declaring it, or a method
     *                overriding that
     * @param before  the old value
     * @param after   the new value
     * @return the changes, its own first
     * @throws Violation with {@link Reason.Registry.Unreachable} when a field
     *                   can't be read
     */
    public List<Change<Object>> changes(@NonNull Element element, @NonNull Object before,
        @NonNull Object after) {
      List<Change<Object>> changes = new ArrayList<>(List.of(new Change<>(element, before, after)));
      for (Component field : record().map(Declared::fields).orElse(List.of())) {
        try {
          java.lang.reflect.Method accessor = field.reflected().orElseThrow().getAccessor();
          changes.add(new Change<>(field, accessor.invoke(before), accessor.invoke(after)));
        } catch (ReflectiveOperationException exception) {
          throw new Violation(new Reason.Registry.Unreachable(field.display()), exception);
        }
      }
      return changes;
    }

    /**
     * Returns the record its type is, when it is one, such as a port or a
     * bundle.
     *
     * @return the record, or empty when its type is none
     */
    public Optional<Type.Record> record() {
      return type instanceof Use.Declared declared && declared.type() instanceof Type.Record record
          ? Optional.of(record)
          : Optional.empty();
    }

    /**
     * Returns the field standing for it, when its type is a record with one
     * field users set: kept under this parameter's key, with its own
     * modifiers, such as a port's number, from 1 to 65535.
     *
     * @return the field, or empty when its type is no such record
     */
    public Optional<Declared> lone() {
      return record()
          .map(Declared::fields)
          .filter(fields -> fields.size() == 1)
          .map(List::getFirst)
          .map(field -> of(field, field.type(), field.annotation(Parameter.class).orElseThrow()));
    }

    /**
     * Returns it and, when its type is a record, each field users set, each
     * under the name a refusal gives it, so rules check them alike.
     *
     * @param at the name a refusal gives this parameter, such as
     *           {@code Server.memory}
     * @return the parameter, then its record's fields, by name, in order
     */
    public Map<String, Declared> parts(@NonNull String at) {
      Map<String, Declared> parts = new LinkedHashMap<>();
      parts.put(at, this);
      record().ifPresent(record -> fields(record).forEach(field -> parts.put(
          String.format("%s.%s", record.display(), field.name()), of(field, field.type(),
              field.annotation(Parameter.class).orElseThrow()))));
      return parts;
    }

  }

  /**
   * On a type, it sits on a document, which then is the parameter.
   */
  record OnDocument() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && type.has(Parameter.class) && !Document.declared(type)
          ? Outcome.refused(Reason.Declaration.displaced(OnDocument.class, type.display(), "Parameter",
              "a document, a default method, or a record's field"))
          : Outcome.holds();
    }
  }

  /**
   * A parameter's document says no place, since it is kept with the type
   * around it.
   */
  @Require(OnDocument.class)
  record Unplaced() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && Document.declared(type)
          ? Outcome.Verdict.of(Document.Placed.written(type)
              .findFirst()
              .map(place -> Reason.Declaration.of(Unplaced.class, type.display(),
                  "%s is a parameter, kept with the type around it, so it says no place, but has @%s.",
                  place.getSimpleName())
                  .withFix(new Fix.Help(String.format("Remove @%s.", place.getSimpleName())))))
          : Outcome.holds();
    }
  }

  /**
   * A parameter sits on a shape whose file keeps keys, or on a registered
   * type.
   */
  record OnKeyedShapeOrRegistered() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(Declared.site(element)
          .filter(parameter -> parameter.holder().filter(type -> type.is(Shaped.File.class)
              || type.has(Registered.class)).isEmpty())
          .map(parameter -> Reason.Declaration.displaced(OnKeyedShapeOrRegistered.class, element.display(),
              "Parameter", "a shape whose file keeps keys, or a registered type")));
    }
  }

  /**
   * A parameter of a file shape is kept in its file, read as Properties,
   * which keeps keys.
   */
  @Require(OnKeyedShapeOrRegistered.class)
  record FileKeepsKeys() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Type> holder = Declared.site(element).flatMap(Declared::holder);
      if (holder.isEmpty()) {
        return Outcome.holds();
      }
      Type type = holder.get();
      Optional<Type> form = Interpreted.of(type).map(Interpreted::as);
      if (!type.is(Shaped.File.class)
          || form.filter(each -> each.is(Properties.class)).isPresent()) {
        return Outcome.holds();
      }
      return Outcome.refused(form
          .map(reads -> Reason.Declaration.of(FileKeepsKeys.class, element.display(),
              "%s is a parameter, but its file's form, %s, keeps no keys.", reads.name())
              .withFix(new Fix.Help("Read the file as Properties.")))
          .orElseGet(() -> Reason.Declaration.of(FileKeepsKeys.class, element.display(),
              "%s is a parameter, but its file reads no form.")
              .withFix(new Fix.Help("Make its type a Shaped.File.Of<Properties>."))));
    }
  }

  /**
   * A parameter is kept under a registered owner. It is judged only where a
   * parameter may sit, so one out of place is refused for that alone.
   *
   * @param retained what each type declaring one keeps
   */
  @Require({FileKeepsKeys.class, Document.Retains.class})
  record HasRegisteredOwner(@Require(Document.Retains.class) @NonNull Relation<Document.Retained> retained)
      implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(retained.about(element)
          .filter(each -> each.key().isEmpty())
          .map(each -> Reason.Declaration.ownerless(HasRegisteredOwner.class, element.display())));
    }
  }

  /**
   * An override of a parameter takes its key and modifiers from the original,
   * so it doesn't restate {@code @Parameter}.
   */
  @Require({ OnKeyedShapeOrRegistered.class, FileKeepsKeys.class })
  record OverrideNotRestated() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Outcome.holds();
      }
      if (type instanceof Type.Record) {
        return Outcome.holds();
      }
      return Outcome.Verdict.of(Declared.inheritedBy(type).stream()
          .filter(inherited -> inherited.name().equals(method.name()))
          .findFirst()
          .map(inherited -> Reason.Declaration.of(OverrideNotRestated.class, type.display(method),
              "%s overrides the parameter %s, so it takes its key and modifiers from there.",
              inherited.key())
              .withFix(new Fix.Help("Remove @Parameter, and change only the default."))));
    }
  }

  /**
   * A parameter has a default: its method has a body returning it. One
   * referring to patches has none, since the player picks them.
   */
  @Require(OverrideNotRestated.class)
  record HasDefault() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Outcome.holds();
      }
      return !(type instanceof Type.Record) && method.modifiers().contains(Modifier.ABSTRACT)
          && !Patch.references(method.returns())
              ? Outcome.refused(Reason.Declaration.of(HasDefault.class, type.display(method),
                  "%s is a parameter with no default.")
                  .withFix(new Fix.Help("Make it a default method whose body returns the default.")))
              : Outcome.holds();
    }
  }

  /**
   * A parameter is a default method of an interface that takes nothing.
   */
  @Require(OverrideNotRestated.class)
  record DefaultMethodTakingNothing() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Outcome.holds();
      }
      return !(type instanceof Type.Record) && !method.modifiers().contains(Modifier.ABSTRACT)
          && (!method.modifiers().contains(Modifier.DEFAULT) || !method.arguments().isEmpty())
              ? Outcome.refused(Reason.Declaration.unfit(DefaultMethodTakingNothing.class, type.display(method),
                  "Parameter",
                  "is a default method of an interface that takes nothing, whose body gives the default"))
              : Outcome.holds();
    }
  }

  /**
   * A parameter, and each field users set of a record it returns, has a type
   * a parameter can be, and, in a file, one a file can keep as text.
   */
  @Require(OverrideNotRestated.class)
  record TypeAllowed()
      implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Declared> parameter = Declared.site(element);
      if (parameter.isEmpty()) {
        return Outcome.holds();
      }
      boolean file = parameter.get().holder().filter(type -> type.is(Shaped.File.class)).isPresent();
      List<Map.Entry<String, Declared>> parts = List.copyOf(parameter.get().parts(element.display()).entrySet());
      for (int index = 0; index < parts.size(); index++) {
        Use use = parts.get(index).getValue().type();
        if (!Declared.worded(use, file, index > 0)) {
          String shown = use.named();
          return Outcome.refused(file
              ? Reason.Declaration.unkeepableInFile(TypeAllowed.class, parts.get(index).getKey(), shown)
              : Reason.Declaration.unkeepable(TypeAllowed.class, parts.get(index).getKey(), shown));
        }
      }
      return Outcome.holds();
    }
  }

  /**
   * A record a parameter returns marks the fields users set.
   */
  @Require(OverrideNotRestated.class)
  record RecordMarksFields() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(Declared.site(element)
          .flatMap(Declared::record)
          .filter(record -> Declared.fields(record).isEmpty())
          .map(record -> Reason.Declaration.of(RecordMarksFields.class, element.display(),
              "%1$s is a %2$s, but none of %2$s's fields carries @Parameter, so users set nothing in it.",
              record.name())
              .withFix(new Fix.Help("Mark the fields users set with @Parameter."))));
    }
  }

  /**
   * A record's lone field users set names no key, since it is kept under its
   * parameter's.
   */
  @Require(OverrideNotRestated.class)
  record LoneFieldNamesNoKey() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(Declared.site(element)
          .flatMap(Declared::record)
          .filter(record -> Declared.fields(record).size() == 1)
          .flatMap(record -> {
            Component lone = Declared.fields(record).getFirst();
            return lone.annotation(Parameter.class)
                .flatMap(written -> written.string("value"))
                .map(key -> Reason.Declaration.of(LoneFieldNamesNoKey.class, String.format("%s.%s", record.display(),
                    lone.name()),
                    """
                        %1$s names the key %2$s, but it's its record's only field users set, so it's kept under its \
                        parameter's key and %2$s is never used.""", key)
                    .withFix(new Fix.Help("Write @Parameter without a key.")));
          }));
    }
  }

  /**
   * No two of a type's parameters, nor two fields of one bundle, share a key.
   * In a file, a bundle's fields are the file's keys, and so are the
   * parameters of a patch an {@link Inline @Inline} parameter names. Each
   * clash is refused at the parameter repeating a key one before it holds.
   */
  @Require(FileKeepsKeys.class)
  record KeysUnique() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Declared> site = Declared.site(element);
      if (site.isEmpty() || site.get().holder().isEmpty()) {
        return Outcome.holds();
      }
      Type type = site.get().holder().get();
      String name = site.get().name();
      Map<String, Declared> inherited = new LinkedHashMap<>();
      Declared.inheritedBy(type).forEach(parameter -> inherited.put(parameter.name(), parameter));
      if (inherited.containsKey(name)) {
        return Outcome.holds();
      }
      boolean file = type.is(Shaped.File.class);
      Map<String, List<String>> keys = new LinkedHashMap<>();
      Map<String, List<String>> owners = new LinkedHashMap<>();
      inherited.values().forEach(parameter -> {
        held(keys, owners, parameter.key(), parameter.name(), "");
        inlined(parameter, file).forEach(each -> held(keys, owners, each.key(), each.name(), ""));
      });
      for (Declared parameter : Declared.declaredOn(type)) {
        if (inherited.containsKey(parameter.name())) {
          continue;
        }
        held(keys, owners, parameter.key(), parameter.name(), parameter.name());
        inlined(parameter, file).forEach(each -> held(keys, owners, each.key(), each.name(), parameter.name()));
        Optional<Type.Record> bundle = parameter.record().filter(record -> Declared.fields(record).size() > 1);
        if (bundle.isEmpty()) {
          continue;
        }
        Map<String, List<String>> fields = file ? keys : new LinkedHashMap<>();
        Map<String, List<String>> owning = file ? owners : new LinkedHashMap<>();
        Declared.fields(bundle.get()).forEach(field -> held(fields, owning, Declared.of(field, field.type(),
            field.annotation(Parameter.class).orElseThrow()).key(), field.name(), parameter.name()));
        Optional<Reason.Declaration> shared = file || !parameter.name().equals(name)
            ? Optional.empty()
            : shared(bundle.get().display(), fields, owning, name);
        if (shared.isPresent()) {
          return Outcome.Verdict.of(shared);
        }
      }
      return Outcome.Verdict.of(shared(type.display(), keys, owners, name));
    }

    /**
     * Returns the parameters a file's parameter writes beside it: those of the
     * patch it names, when it is {@link Inline @Inline}.
     *
     * @param parameter the parameter
     * @param file      whether it is kept in a file
     * @return the patch's parameters, inherited first, none when it inlines
     *         nothing
     */
    private static List<Declared> inlined(Declared parameter, boolean file) {
      return file && parameter.about().has(Inline.class) && parameter.type() instanceof Use.Declared patch
          ? Stream.concat(Declared.inheritedBy(patch.type()).stream(), Declared.declaredOn(patch.type()).stream())
              .toList()
          : List.of();
    }

    /**
     * Adds a name holding a key, and the parameter it belongs to.
     *
     * @param keys      the names holding each key, which this adds to
     * @param owners    the parameter each of those names belongs to, which this
     *                  adds to
     * @param key       the key
     * @param name      the parameter or field holding it
     * @param parameter the parameter it belongs to, empty for an inherited one
     */
    private static void held(Map<String, List<String>> keys, Map<String, List<String>> owners, String key,
        String name, String parameter) {
      keys.computeIfAbsent(key, _ -> new ArrayList<>()).add(name);
      owners.computeIfAbsent(key, _ -> new ArrayList<>()).add(parameter);
    }

    /**
     * Refuses the first key a parameter repeats from one before it.
     *
     * @param name      the type or bundle, as the refusal names it
     * @param keys      the names holding each key
     * @param owners    the parameter each of those names belongs to
     * @param parameter the parameter judged
     * @return the refusal, or empty when it repeats no key
     */
    private static Optional<Reason.Declaration> shared(String name, Map<String, List<String>> keys,
        Map<String, List<String>> owners, String parameter) {
      return keys.entrySet().stream()
          .filter(entry -> !entry.getKey().isEmpty() && entry.getValue().size() > 1
              && owners.get(entry.getKey()).get(1).equals(parameter))
          .findFirst()
          .map(entry -> Reason.Declaration.of(KeysUnique.class, name, "%1$s keeps %3$s and %4$s under one key, %2$s.",
              entry.getKey(), entry.getValue().get(0), entry.getValue().get(1))
              .withFix(new Fix.Help("Give each its own key.")));
    }
  }

  /**
   * Declares a parameter where {@code @Parameter} is written on a method,
   * and passes it to each method overriding it, which takes its key and
   * modifiers from there.
   */
  record Declares() implements Rule.Compile<Declared> {

    @Override
    public Outcome<Declared> process(@NonNull Element element) {
      return Declared.site(element).<Outcome<Declared>>map(Outcome::of).orElseGet(Outcome::holds);
    }

    @Override
    public List<Element> inheritsFrom(@NonNull Element element) {
      return element instanceof Method method ? List.copyOf(method.overridden()) : List.of();
    }
  }

  /**
   * Gives each parameter's default, as a change into it, so whatever judges a
   * change judges the default as the registry loads it: where the parameter is
   * declared, and at each method overriding it. It is asked of the loaded
   * method, as core would for a Cat that sets none. A parameter typed with a
   * patch has none.
   *
   * @param declared each parameter, as declared or inherited
   */
  @Require(Declares.class)
  record Defaults(@Require(Declares.class) @NonNull Relation<Declared> declared)
      implements Rule.Runtime<Change<Object>> {

    @Override
    public Outcome<Change<Object>> process(@NonNull Element element) {
      Optional<Declared> found = declared.about(element);
      Optional<Type> around = switch (element) {
        case Method method when method.declaring() instanceof Type.Interface type -> Optional.of(type);
        case Type.Interface document -> Optional.of(document);
        default -> Optional.empty();
      };
      if (found.isEmpty() || around.isEmpty() || Patch.references(found.get().type())) {
        return Outcome.holds();
      }
      Declared parameter = found.get();
      Class<?> loaded = around.get().reflected().orElseThrow();
      Object defaults = Proxy.newProxyInstance(loaded.getClassLoader(), new Class<?>[] { loaded },
          (proxy, called, arguments) -> {
            if (called.isDefault()) {
              return InvocationHandler.invokeDefault(proxy, called, arguments);
            }
            throw new IllegalStateException(String.format("%s.%s gives no default.", loaded.getName(),
                called.getName()));
          });
      Object value;
      try {
        value = (element instanceof Method method ? method.reflected().orElseThrow() : loaded.getMethod("get"))
            .invoke(defaults);
      } catch (ReflectiveOperationException | RuntimeException exception) {
        throw new Violation(new Reason.Registry.Unreachable(element.display()), exception);
      }
      return value == null ? Outcome.holds() : Outcome.happens(parameter.changes(element, value, value));
    }
  }

}
