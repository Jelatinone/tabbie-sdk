package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.invoke.MethodType;
import java.lang.reflect.AccessFlag;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.code.Values;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.form.Properties;
import cat.tabbie.sdk.moment.Command;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Layout;
import cat.tabbie.sdk.shape.Untracked;
import lombok.NonNull;

/**
 * Says what it marks is about the parameter with this key, a value users
 * set. On a default method that takes nothing, of a shape whose file keeps
 * keys, such as {@link cat.tabbie.sdk.form.Properties}, or of a registered
 * type, it declares the parameter: the method's body gives the default, and
 * once the Cat is set, the method answers its value instead, from the patch,
 * then the Coat, then the default. In a file, the parameter is written under
 * its key before each run and read back on import; elsewhere it is kept on
 * the Coat, or on each one for a {@link Patch patch}'s. A
 * {@link cat.tabbie.sdk.moment.Change.After change method} names the parameter
 * it watches itself.
 *
 * <p>
 * A parameter is a string, a number, a boolean or an enum, a record, or a
 * list of those or of records, outside a file. Typed with a
 * {@link Patch patch}, or a list of one, it refers to ones the Cat holds,
 * and is kept by their names, such as a server's setting naming the World
 * it runs; it has no default, since the player picks them. A record's
 * fields carrying this annotation too are what users set, each one of the
 * same types but a record; its other fields come from the parameter's
 * default. A record with one such field, such as
 * {@link cat.tabbie.sdk.platform.Port}, is kept as that field, under the
 * parameter's own key. A record with more is a bundle: each field is kept
 * under its own key, and in a file, a bundle's fields are the file's keys. A
 * number may be bounded with {@link #min()} and {@link #max()}, and a value
 * outside them is refused.
 *
 * <p>
 * A type extending one with parameters changes a default by overriding the
 * method, without this annotation: the key and bounds stay the original's,
 * and a redefinition keeps its values with the original's.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.RECORD_COMPONENT})
@Ruled({Parameter.OnKeyedShapeOrRegistered.class, Parameter.FileKeepsKeys.class, Parameter.NotUntracked.class,
    Parameter.HasRegisteredOwner.class, Parameter.OverrideNotRestated.class, Parameter.HasDefault.class,
    Parameter.DefaultMethodTakingNothing.class, Parameter.TypeAllowed.class, Parameter.OnlyNumbersBounded.class,
    Parameter.BoundsInOrder.class, Parameter.RecordMarksFields.class, Parameter.LoneFieldNamesNoKey.class,
    Parameter.KeysUnique.class, Command.RecordsUnique.class, Parameter.Declares.class,
    Parameter.DefaultsWithinBounds.class, Metatabbie.Claims.class})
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
   * or the record field's. A record's lone field is kept under the
   * parameter's key, so it names none.
   *
   * @return the key, such as {@code max-players}, or empty for the name
   */
  String value() default "";

  /**
   * Returns the lowest value a number may be.
   *
   * @return the lower bound, or negative infinity for none
   */
  double min() default Double.NEGATIVE_INFINITY;

  /**
   * Returns the highest value a number may be.
   *
   * @return the upper bound, or positive infinity for none
   */
  double max() default Double.POSITIVE_INFINITY;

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
  record Declared(@NonNull String name, @NonNull String key, @NonNull Use type, double min, double max) {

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
      return TYPES.stream().anyMatch(use::is) || use.type().filter(each -> each.is(Enum.class)).isPresent();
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
      if (use.is(List.class)) {
        return !file && use.arguments().size() == 1 && worded(use.arguments().getFirst(), false, within);
      }
      Optional<Type> record = use.type().filter(Type.Record.class::isInstance);
      if (record.isPresent() && fields(record.get()).size() == 1) {
        Use lone = fields(record.get()).getFirst().type();
        return plain(lone) || !file && lone.is(List.class) && lone.arguments().size() == 1
            && plain(lone.arguments().getFirst());
      }
      return !within && record.isPresent();
    }

    /**
     * Reads a {@code @Parameter} as written on a method or a record's field.
     *
     * @param name    the method's or field's name
     * @param type    its type, as written
     * @param written the annotation's values
     * @return the parameter
     */
    public static Declared of(@NonNull String name, @NonNull Use type,
        @NonNull Values written) {
      return new Declared(name, written.string("value").orElse(name), type,
          written.strings("min").stream().findFirst().map(Double::parseDouble).orElse(Double.NEGATIVE_INFINITY),
          written.strings("max").stream().findFirst().map(Double::parseDouble).orElse(Double.POSITIVE_INFINITY));
    }

    /**
     * Reads the parameters a type declares itself: each of its methods
     * carrying {@code @Parameter}. A record declares none, since a record's
     * fields are its components.
     *
     * @param type the type, as a reader sees it
     * @return the parameters, by method name, empty when it declares none
     */
    public static List<Declared> declaredOn(@NonNull Type type) {
      if (type instanceof Type.Record) {
        return List.of();
      }
      return type.methods().stream()
          .flatMap(method -> method.annotation(Parameter.class)
              .map(written -> of(method.name(), method.returns(), written))
              .stream())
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
     * Returns the field standing for it, when its type is a record with one
     * field users set: kept under this parameter's key, with its own bounds,
     * such as a port's number from 1 to 65535.
     *
     * @return the field, or empty when its type is no such record
     */
    public Optional<Declared> lone() {
      return type.type()
          .map(Declared::fields)
          .filter(fields -> fields.size() == 1)
          .map(List::getFirst)
          .map(field -> of(field.name(), field.type(), field.annotation(Parameter.class).orElseThrow()));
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
      type.type().filter(Type.Record.class::isInstance).ifPresent(record -> fields(record).forEach(field -> parts.put(
          String.format("%s.%s", record.display(), field.name()), of(field.name(), field.type(),
              field.annotation(Parameter.class).orElseThrow()))));
      return parts;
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
   * A parameter sits on a shape whose file keeps keys, or on a registered
   * type.
   */
  record OnKeyedShapeOrRegistered() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)
          || type instanceof Type.Record) {
        return Optional.empty();
      }
      return Layout.of(type).kind().filter(Layout.Kind.FILE::equals).isPresent() || type.has(Registered.class)
          ? Optional.empty()
          : Optional.of(Reason.Declaration.displaced(OnKeyedShapeOrRegistered.class, method.display(), "Parameter",
              "a shape whose file keeps keys, or a registered type"));
    }
  }

  /**
   * A parameter of a file shape is kept in its file, read as Properties,
   * which keeps keys.
   */
  @Require(OnKeyedShapeOrRegistered.class)
  record FileKeepsKeys() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)
          || type instanceof Type.Record) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      Optional<Type> form = layout.form();
      if (layout.kind().filter(Layout.Kind.FILE::equals).isEmpty()
          || form.filter(each -> each.is(Properties.class)).isPresent()) {
        return Optional.empty();
      }
      return Optional.of(form
          .map(reads -> Reason.Declaration.of(FileKeepsKeys.class, method.display(),
              "%s is a parameter, but its file's form, %s, keeps no keys.", reads.name())
              .withFix(new Fix.Help("Read the file as Properties.")))
          .orElseGet(() -> Reason.Declaration.of(FileKeepsKeys.class, method.display(),
              "%s is a parameter, but its file reads no form.")
              .withFix(new Fix.Help("Make its type a Shaped.File.Of<Properties>."))));
    }
  }

  /**
   * A parameter's type isn't {@code @Untracked}: a Cat's parameters travel
   * with it, not with its Bed.
   */
  @Require(FileKeepsKeys.class)
  record NotUntracked() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)
          || type instanceof Type.Record) {
        return Optional.empty();
      }
      return type.has(Untracked.class)
          ? Optional.of(Reason.Declaration.of(NotUntracked.class, method.display(), """
              %s is a parameter, so its type can't be @Untracked: a Cat's parameters travel with it, not with its \
              Bed.""").withFix(new Fix.Remove("@Untracked")))
          : Optional.empty();
    }
  }

  /**
   * A parameter is kept under a registered owner.
   */
  @Require(FileKeepsKeys.class)
  record HasRegisteredOwner() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)
          || type instanceof Type.Record) {
        return Optional.empty();
      }
      return Metatabbie.Retained.of(type).key().isEmpty()
          ? Optional.of(Reason.Declaration.ownerless(HasRegisteredOwner.class, method.display()))
          : Optional.empty();
    }
  }

  /**
   * An override of a parameter takes its key and bounds from the original,
   * so it doesn't restate {@code @Parameter}.
   */
  @Require({OnKeyedShapeOrRegistered.class, FileKeepsKeys.class})
  record OverrideNotRestated() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      if (type instanceof Type.Record) {
        return Optional.empty();
      }
      return Declared.inheritedBy(type).stream()
          .filter(inherited -> inherited.name().equals(method.name()))
          .findFirst()
          .map(inherited -> Reason.Declaration.of(OverrideNotRestated.class, type.display(method),
              "%s overrides the parameter %s, so it takes its key and bounds from there.",
              inherited.key())
              .withFix(new Fix.Help("Remove @Parameter, and change only the default.")));
    }
  }

  /**
   * A parameter has a default: its method has a body returning it. One
   * referring to patches has none, since the player picks them.
   */
  @Require(OverrideNotRestated.class)
  record HasDefault() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      return !(type instanceof Type.Record) && method.flags().contains(AccessFlag.ABSTRACT)
          && !Patch.references(method.returns())
          ? Optional.of(Reason.Declaration.of(HasDefault.class, type.display(method),
              "%s is a parameter with no default.")
              .withFix(new Fix.Help("Make it a default method whose body returns the default.")))
          : Optional.empty();
    }
  }

  /**
   * A parameter is a default method of an interface that takes nothing.
   */
  @Require(OverrideNotRestated.class)
  record DefaultMethodTakingNothing() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      return !(type instanceof Type.Record) && !method.flags().contains(AccessFlag.ABSTRACT)
          && (!method.defaulted() || !method.arguments().isEmpty())
              ? Optional.of(Reason.Declaration.unfit(DefaultMethodTakingNothing.class, type.display(method),
                  "Parameter",
                  "is a default method of an interface that takes nothing, whose body gives the default"))
              : Optional.empty();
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
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      Layout layout = Layout.of(type);
      if (type instanceof Type.Record) {
        return Optional.empty();
      }
      boolean file = layout.kind().filter(Layout.Kind.FILE::equals).isPresent();
      List<Map.Entry<String, Declared>> parts = List.copyOf(Declared.of(method.name(), method.returns(),
          method.annotation(Parameter.class).orElseThrow())
          .parts(type.display(method)).entrySet());
      for (int index = 0; index < parts.size(); index++) {
        Use use = parts.get(index).getValue().type();
        if (!Declared.worded(use, file, index > 0)) {
          String shown = use.type().map(Type::name).orElse(use.qualified());
          return Optional.of(file
              ? Reason.Declaration.unkeepableInFile(TypeAllowed.class, parts.get(index).getKey(), shown)
              : Reason.Declaration.unkeepable(TypeAllowed.class, parts.get(index).getKey(), shown));
        }
      }
      return Optional.empty();
    }
  }

  /**
   * Only a number is bounded.
   */
  @Require(OverrideNotRestated.class)
  record OnlyNumbersBounded() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      if (type instanceof Type.Record) {
        return Optional.empty();
      }
      return Declared.of(method.name(), method.returns(), method.annotation(Parameter.class).orElseThrow())
          .parts(type.display(method)).entrySet().stream()
          .filter(part -> part.getValue().bounded() && !Declared.numeric(part.getValue().type()))
          .findFirst()
          .map(part -> Reason.Declaration.of(OnlyNumbersBounded.class, part.getKey(),
              "%s names a min or a max, but its type, %s, isn't a number.", part.getValue().type().type()
                  .map(Type::name).orElse(part.getValue().type().qualified()))
              .withFix(new Fix.Help("Bound only numbers, or remove the bounds.")));
    }
  }

  /**
   * A number's bounds run the right way round, its min no more than its max.
   */
  @Require(OnlyNumbersBounded.class)
  record BoundsInOrder() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      if (type instanceof Type.Record) {
        return Optional.empty();
      }
      return Declared.of(method.name(), method.returns(), method.annotation(Parameter.class).orElseThrow())
          .parts(type.display(method)).entrySet().stream()
          .filter(part -> part.getValue().min() > part.getValue().max())
          .findFirst()
          .map(part -> Reason.Declaration.of(BoundsInOrder.class, part.getKey(), "%s's bounds, %s, run backwards.",
              part.getValue().bounds())
              .withFix(new Fix.Help("Swap its min and max.")));
    }
  }

  /**
   * A record a parameter returns marks the fields users set.
   */
  @Require(OverrideNotRestated.class)
  record RecordMarksFields() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      if (type instanceof Type.Record) {
        return Optional.empty();
      }
      return method.returns().type()
          .filter(record -> record instanceof Type.Record && Declared.fields(record).isEmpty())
          .map(record -> Reason.Declaration.of(RecordMarksFields.class, type.display(method),
              "%1$s is a %2$s, but none of %2$s's fields carries @Parameter, so users set nothing in it.",
              record.name())
              .withFix(new Fix.Help("Mark the fields users set with @Parameter.")));
    }
  }

  /**
   * A record's lone field users set names no key, since it is kept under its
   * parameter's.
   */
  @Require(OverrideNotRestated.class)
  record LoneFieldNamesNoKey() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)) {
        return Optional.empty();
      }
      if (type instanceof Type.Record) {
        return Optional.empty();
      }
      return method.returns().type()
          .filter(record -> record instanceof Type.Record && Declared.fields(record).size() == 1)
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
          });
    }
  }

  /**
   * No two of a type's parameters, nor two fields of one bundle, share a key.
   * In a file, a bundle's fields are the file's keys. Each clash is refused
   * at the parameter repeating a key one before it holds.
   */
  @Require(FileKeepsKeys.class)
  record KeysUnique() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Method method) || !(method.parent().orElseThrow() instanceof Type type)
          || type instanceof Type.Record) {
        return Optional.empty();
      }
      Map<String, Declared> inherited = new LinkedHashMap<>();
      Declared.inheritedBy(type).forEach(parameter -> inherited.put(parameter.name(), parameter));
      if (inherited.containsKey(method.name())) {
        return Optional.empty();
      }
      boolean file = Layout.of(type).kind().filter(Layout.Kind.FILE::equals).isPresent();
      Map<String, List<String>> keys = new LinkedHashMap<>();
      Map<String, List<String>> owners = new LinkedHashMap<>();
      inherited.values().forEach(parameter -> held(keys, owners, parameter.key(), parameter.name(), ""));
      for (Declared parameter : Declared.declaredOn(type)) {
        if (inherited.containsKey(parameter.name())) {
          continue;
        }
        held(keys, owners, parameter.key(), parameter.name(), parameter.name());
        Optional<Type> bundle = parameter.type().type()
            .filter(record -> record instanceof Type.Record && Declared.fields(record).size() > 1);
        if (bundle.isEmpty()) {
          continue;
        }
        Map<String, List<String>> fields = file ? keys : new LinkedHashMap<>();
        Map<String, List<String>> owning = file ? owners : new LinkedHashMap<>();
        Declared.fields(bundle.get()).forEach(field -> held(fields, owning, Declared.of(field.name(), field.type(),
            field.annotation(Parameter.class).orElseThrow()).key(), field.name(), parameter.name()));
        Optional<Reason.Declaration> shared = file || !parameter.name().equals(method.name())
            ? Optional.empty()
            : shared(bundle.get().display(), fields, owning, method.name());
        if (shared.isPresent()) {
          return shared;
        }
      }
      return shared(type.display(), keys, owners, method.name());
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
   * bounds from there.
   */
  record Declares() implements Rule.Compile<Declared> {

    @Override
    public Outcome<Declared> process(@NonNull Element element) {
      if (!(element instanceof Method method) || method.parent().filter(Type.Record.class::isInstance).isPresent()) {
        return Outcome.holds();
      }
      return method.annotation(Parameter.class)
          .<Outcome<Declared>>map(written -> Outcome.of(Declared.of(method.name(), method.returns(), written)))
          .orElseGet(Outcome::holds);
    }

    @Override
    public List<Element> inheritsFrom(@NonNull Element element) {
      return element instanceof Method method ? List.copyOf(method.overridden()) : List.of();
    }
  }

  /**
   * The default a parameter gives lies within its bounds, and so do its
   * record's fields', checked at load by calling it once, as the runner would
   * for a Cat that sets none: where it is declared, and at each method
   * overriding it.
   *
   * @param parameter the parameter, as declared or inherited
   * @param loaded    the type, as loaded
   */
  record DefaultsWithinBounds(@Require(Declares.class) Declared parameter, @NonNull Class<?> loaded)
      implements Rule.Runtime.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!loaded.isInterface() || Patch.references(parameter.type())) {
        return Optional.empty();
      }
      Object defaults = Proxy.newProxyInstance(loaded.getClassLoader(), new Class<?>[] {loaded},
          (proxy, called, arguments) -> {
            if (called.isDefault()) {
              return InvocationHandler.invokeDefault(proxy, called, arguments);
            }
            throw new IllegalStateException(String.format("%s.%s gives no default.", loaded.getName(),
                called.getName()));
          });
      String name = element.display();
      Object value;
      try {
        value = loaded.getMethod(parameter.name()).invoke(defaults);
      } catch (ReflectiveOperationException | RuntimeException exception) {
        throw new Violation(new Reason.Registry.Unreachable(name), exception);
      }
      return within(name, parameter, value)
          .or(() -> value instanceof Record bundle ? bundled(bundle) : Optional.empty());
    }

    /**
     * Refuses the first field of a default bundle lying outside its own
     * bounds.
     *
     * @param bundle the bundle a parameter's default gives
     * @return the refusal, or empty when each field lies within its bounds
     * @throws Violation with {@link Reason.Registry.Unreachable} when a field
     *                   can't be read
     */
    private static Optional<Reason.Declaration> bundled(Record bundle) {
      Type read = Type.of(bundle.getClass());
      List<Component> fields = ((Type.Record) read).components();
      RecordComponent[] components = bundle.getClass().getRecordComponents();
      for (int index = 0; index < components.length; index++) {
        Component field = fields.get(index);
        Optional<Declared> part = field.annotation(Parameter.class)
            .map(written -> Declared.of(field.name(), field.type(), written));
        if (part.isEmpty()) {
          continue;
        }
        String within = String.format("%s.%s", read.display(), field.name());
        try {
          Optional<Reason.Declaration> outside = within(within, part.get(),
              components[index].getAccessor().invoke(bundle));
          if (outside.isPresent()) {
            return outside;
          }
        } catch (ReflectiveOperationException exception) {
          throw new Violation(new Reason.Registry.Unreachable(within), exception);
        }
      }
      return Optional.empty();
    }

    /**
     * Refuses a number outside its parameter's bounds.
     *
     * @param name      the parameter or field, as the refusal names it
     * @param parameter the parameter, with its bounds
     * @param value     its default
     * @return the refusal, or empty when the default lies within its bounds
     */
    private static Optional<Reason.Declaration> within(String name, Declared parameter, Object value) {
      return value instanceof Number number
          && (number.doubleValue() < parameter.min() || number.doubleValue() > parameter.max())
              ? Optional.of(Reason.Declaration.of(DefaultsWithinBounds.class, name,
                  "%s defaults to %s, outside its bounds, %s.",
                  String.valueOf(value), parameter.bounds())
                  .withFix(new Fix.Help("Give it a default within them.")))
              : Optional.empty();
    }
  }

}
