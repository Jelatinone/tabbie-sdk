package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.form.Properties;
import cat.tabbie.sdk.moment.Change;
import cat.tabbie.sdk.moment.Command;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.shape.Layout;
import cat.tabbie.sdk.shape.Untracked;
import lombok.NonNull;

/**
 * Marks a value users set: a parameter. It sits on a default method that
 * takes nothing, of a shape whose file keeps keys, such as
 * {@link cat.tabbie.sdk.form.Properties}, of a distribution, or of a
 * {@link Coat} kind. The method's body gives the default; once the Cat is
 * set, the method answers its value instead, from the layer, then the Coat,
 * then the default. In a file, the parameter is written under its key before
 * each run and read back on import; elsewhere it is kept on the Coat, or on
 * each layer for a Coat kind's.
 *
 * <p>
 * A parameter is a string, a number, a boolean or an enum, a record, or a
 * list of those or of records, outside a file. Typed with a {@link Coat}
 * kind, or a list of one, it refers to layers the Cat holds, and is kept by
 * their names, such as a server's setting naming the World it runs; it has
 * no default, since the player picks the layers. A record's fields carrying
 * this annotation too are what users set, each one of the same types but a
 * record; its other fields come from the parameter's default. A record with
 * one such field, such as {@link cat.tabbie.sdk.platform.Port}, is kept as
 * that field, under the parameter's own key. A record with more is a bundle:
 * each field is kept under its own key, and in a file, a bundle's fields are
 * the file's keys. A number may be bounded with {@link #min()} and
 * {@link #max()}, and a value outside them is refused.
 *
 * <p>
 * A type extending one with parameters changes a default by overriding the
 * method, without this annotation: the key and bounds stay the original's,
 * and a redefinition keeps its values with the original's.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.RECORD_COMPONENT})
@Ruled({Parameter.OnKeyedShapeDistributionOrCoat.class, Parameter.FileKeepsKeys.class, Parameter.NotUntracked.class,
    Parameter.HasRegisteredOwner.class, Parameter.OverrideNotRestated.class, Parameter.HasDefault.class,
    Parameter.DefaultMethodTakingNothing.class, Parameter.TypeAllowed.class, Parameter.OnlyNumbersBounded.class,
    Parameter.BoundsInOrder.class, Parameter.RecordMarksFields.class, Parameter.LoneFieldNamesNoKey.class,
    Parameter.KeysUnique.class, Parameter.CommandRecordsUnique.class, Parameter.DefaultsWithinBounds.class})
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
  record Declared(@NonNull String name, @NonNull String key, @NonNull Declaration.Use type, double min, double max) {

    /**
     * Reads a {@code @Parameter} as written on a method or a record's field.
     *
     * @param name    the method's or field's name
     * @param type    its type, as written
     * @param written the annotation's values
     * @return the parameter
     */
    public static Declared of(@NonNull String name, @NonNull Declaration.Use type,
        @NonNull Declaration.Values written) {
      return new Declared(name, written.string("value").orElse(name), type,
          written.strings("min").stream().findFirst().map(Double::parseDouble).orElse(Double.NEGATIVE_INFINITY),
          written.strings("max").stream().findFirst().map(Double::parseDouble).orElse(Double.POSITIVE_INFINITY));
    }

    /**
     * Reads the parameters a type declares itself: each of its methods
     * carrying {@code @Parameter}, but its change methods, which name the
     * parameter they watch. A record declares none, since a record's fields
     * are its components.
     *
     * @param type the type, as a reader sees it
     * @return the parameters, by method name, empty when it declares none
     */
    public static List<Declared> declaredOn(@NonNull Declaration.Type type) {
      if (type.record()) {
        return List.of();
      }
      return type.methods().stream()
          .filter(method -> !method.has(Change.After.class))
          .flatMap(method -> method.annotation(Parameter.class)
              .map(written -> of(method.name(), method.returns(), written))
              .stream())
          .toList();
    }

    /**
     * Reads the parameters the types a type extends declare, through its
     * {@link Declaration.Type#lineage() lineage}: nearest first, each once by
     * its method's name.
     *
     * @param type the type, as a reader sees it
     * @return the parameters, empty when what it extends declares none
     */
    public static List<Declared> inheritedBy(@NonNull Declaration.Type type) {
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
          .map(Declaration.Type::fields)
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
      type.type().filter(Declaration.Type::record).ifPresent(record -> record.fields().forEach(field -> parts.put(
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
   * A parameter sits on a shape whose file keeps keys, a distribution or a
   * Coat kind.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  record OnKeyedShapeDistributionOrCoat(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return Declared.declaredOn(type).isEmpty() || layout.kind().filter(Layout.Kind.FILE::equals).isPresent()
          || type.is(Distribution.class) || type.is(Coat.class)
              ? Optional.empty()
              : Optional.of(Reason.Declaration.displaced(OnKeyedShapeDistributionOrCoat.class, type.display(),
                  "Parameter",
                  "a shape whose file keeps keys, a distribution or a Coat kind"));
    }
  }

  /**
   * A file shape declaring parameters reads its file as Properties, which
   * keeps keys.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(OnKeyedShapeDistributionOrCoat.class)
  record FileKeepsKeys(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      Optional<Declaration.Type> form = layout.form();
      if (Declared.declaredOn(type).isEmpty() || layout.kind().filter(Layout.Kind.FILE::equals).isEmpty()
          || form.filter(each -> each.is(Properties.class)).isPresent()) {
        return Optional.empty();
      }
      return Optional.of(form
          .map(reads -> Reason.Declaration.of(FileKeepsKeys.class, type.display(),
              "%s declares parameters, but its form, %s, keeps no keys.", reads.name())
              .withFix(new Fix.Help("Read the file as Properties.")))
          .orElseGet(() -> Reason.Declaration.of(FileKeepsKeys.class, type.display(),
              "%s declares parameters, but reads no form.")
              .withFix(new Fix.Help("Make it a Shaped.File.Of<Properties>."))));
    }
  }

  /**
   * A type declaring parameters isn't {@code @Untracked}: a Cat's parameters
   * travel with it, not with its Bed.
   *
   * @param type the declared type
   */
  @Rule.After(FileKeepsKeys.class)
  record NotUntracked(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return !Declared.declaredOn(type).isEmpty() && type.has(Untracked.class)
          ? Optional.of(Reason.Declaration.of(NotUntracked.class, type.display(), """
              %s declares parameters, so it can't be @Untracked: a Cat's parameters travel with it, not with its \
              Bed.""").withFix(new Fix.Remove("@Untracked")))
          : Optional.empty();
    }
  }

  /**
   * A type declaring parameters is kept under a registered owner.
   *
   * @param type     the declared type
   * @param retained what it keeps
   */
  @Rule.After(FileKeepsKeys.class)
  record HasRegisteredOwner(@NonNull Declaration.Type type, @NonNull Metatabbie.Retained retained) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return !Declared.declaredOn(type).isEmpty() && retained.key().isEmpty()
          ? Optional.of(Reason.Declaration.ownerless(HasRegisteredOwner.class, type.display()))
          : Optional.empty();
    }
  }

  /**
   * An override of a parameter takes its key and bounds from the original,
   * so it doesn't restate {@code @Parameter}.
   *
   * @param type   the declared type
   * @param method the parameter's method
   */
  @Rule.After({OnKeyedShapeDistributionOrCoat.class, FileKeepsKeys.class})
  record OverrideNotRestated(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      if (type.record() || method.has(Change.After.class)) {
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
   * referring to layers has none, since the player picks them.
   *
   * @param type   the declared type
   * @param method the parameter's method
   */
  @Rule.After(OverrideNotRestated.class)
  record HasDefault(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return !type.record() && !method.has(Change.After.class) && method.abstracted()
          && !method.returns().references()
          ? Optional.of(Reason.Declaration.of(HasDefault.class, type.display(method),
              "%s is a parameter with no default.")
              .withFix(new Fix.Help("Make it a default method whose body returns the default.")))
          : Optional.empty();
    }
  }

  /**
   * A parameter is a default method of an interface that takes nothing.
   *
   * @param type   the declared type
   * @param method the parameter's method
   */
  @Rule.After(OverrideNotRestated.class)
  record DefaultMethodTakingNothing(@NonNull Declaration.Type type,
      @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return !type.record() && !method.has(Change.After.class) && !method.abstracted()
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
   *
   * @param type   the declared type
   * @param method the parameter's method
   * @param layout the type's layout
   */
  @Rule.After(OverrideNotRestated.class)
  record TypeAllowed(@NonNull Declaration.Type type, @NonNull Declaration.Method method, @NonNull Layout layout)
      implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      if (type.record() || method.has(Change.After.class)) {
        return Optional.empty();
      }
      boolean file = layout.kind().filter(Layout.Kind.FILE::equals).isPresent();
      List<Map.Entry<String, Declared>> parts = List.copyOf(Declared.of(method.name(), method.returns(),
          method.annotation(Parameter.class).orElseThrow())
          .parts(type.display(method)).entrySet());
      for (int index = 0; index < parts.size(); index++) {
        Declaration.Use use = parts.get(index).getValue().type();
        if (!use.worded(file, index > 0)) {
          String shown = use.type().map(Declaration.Type::name).orElse(use.qualified());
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
   *
   * @param type   the declared type
   * @param method the parameter's method
   */
  @Rule.After(OverrideNotRestated.class)
  record OnlyNumbersBounded(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      if (type.record() || method.has(Change.After.class)) {
        return Optional.empty();
      }
      return Declared.of(method.name(), method.returns(), method.annotation(Parameter.class).orElseThrow())
          .parts(type.display(method)).entrySet().stream()
          .filter(part -> part.getValue().bounded() && !part.getValue().type().numeric())
          .findFirst()
          .map(part -> Reason.Declaration.of(OnlyNumbersBounded.class, part.getKey(),
              "%s names a min or a max, but its type, %s, isn't a number.", part.getValue().type().type()
                  .map(Declaration.Type::name).orElse(part.getValue().type().qualified()))
              .withFix(new Fix.Help("Bound only numbers, or remove the bounds.")));
    }
  }

  /**
   * A number's bounds run the right way round, its min no more than its max.
   *
   * @param type   the declared type
   * @param method the parameter's method
   */
  @Rule.After(OnlyNumbersBounded.class)
  record BoundsInOrder(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      if (type.record() || method.has(Change.After.class)) {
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
   *
   * @param type   the declared type
   * @param method the parameter's method
   */
  @Rule.After(OverrideNotRestated.class)
  record RecordMarksFields(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      if (type.record() || method.has(Change.After.class)) {
        return Optional.empty();
      }
      return method.returns().type()
          .filter(record -> record.record() && record.fields().isEmpty())
          .map(record -> Reason.Declaration.of(RecordMarksFields.class, type.display(method),
              "%1$s is a %2$s, but none of %2$s's fields carries @Parameter, so users set nothing in it.",
              record.name())
              .withFix(new Fix.Help("Mark the fields users set with @Parameter.")));
    }
  }

  /**
   * A record's lone field users set names no key, since it is kept under its
   * parameter's.
   *
   * @param type   the declared type
   * @param method the parameter's method
   */
  @Rule.After(OverrideNotRestated.class)
  record LoneFieldNamesNoKey(@NonNull Declaration.Type type, @NonNull Declaration.Method method) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      if (type.record() || method.has(Change.After.class)) {
        return Optional.empty();
      }
      return method.returns().type()
          .filter(record -> record.record() && record.fields().size() == 1)
          .flatMap(record -> {
            Declaration.Component lone = record.fields().getFirst();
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
   * In a file, a bundle's fields are the file's keys.
   *
   * @param type   the declared type
   * @param layout its layout
   */
  @Rule.After(FileKeepsKeys.class)
  record KeysUnique(@NonNull Declaration.Type type, @NonNull Layout layout) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<Declared> declared = Declared.declaredOn(type);
      if (declared.isEmpty()) {
        return Optional.empty();
      }
      boolean file = layout.kind().filter(Layout.Kind.FILE::equals).isPresent();
      Map<String, Declared> inherited = new LinkedHashMap<>();
      Declared.inheritedBy(type).forEach(parameter -> inherited.put(parameter.name(), parameter));
      Map<String, List<String>> keys = new LinkedHashMap<>();
      inherited.values().forEach(parameter -> keys.computeIfAbsent(parameter.key(), _ -> new ArrayList<>())
          .add(parameter.name()));
      for (Declared parameter : declared) {
        if (inherited.containsKey(parameter.name())) {
          continue;
        }
        keys.computeIfAbsent(parameter.key(), _ -> new ArrayList<>()).add(parameter.name());
        Optional<Declaration.Type> bundle = parameter.type().type()
            .filter(record -> record.record() && record.fields().size() > 1);
        if (bundle.isEmpty()) {
          continue;
        }
        Map<String, List<String>> fields = file ? keys : new LinkedHashMap<>();
        bundle.get().fields().forEach(field -> fields.computeIfAbsent(Declared.of(field.name(), field.type(),
            field.annotation(Parameter.class).orElseThrow()).key(), _ -> new ArrayList<>()).add(field.name()));
        Optional<Reason.Declaration> shared = file ? Optional.empty() : shared(bundle.get().display(), fields);
        if (shared.isPresent()) {
          return shared;
        }
      }
      return shared(type.display(), keys);
    }

    /**
     * Refuses the first key two parameters or fields share.
     *
     * @param name the type or bundle, as the refusal names it
     * @param keys the names declaring each key
     * @return the refusal, or empty when no two share a key
     */
    private static Optional<Reason.Declaration> shared(String name, Map<String, List<String>> keys) {
      return keys.entrySet().stream()
          .filter(entry -> !entry.getKey().isEmpty() && entry.getValue().size() > 1)
          .findFirst()
          .map(entry -> Reason.Declaration.of(KeysUnique.class, name, "%1$s keeps %3$s and %4$s under one key, %2$s.",
              entry.getKey(), entry.getValue().get(0), entry.getValue().get(1))
              .withFix(new Fix.Help("Give each its own key.")));
    }
  }

  /**
   * No two of a type's parameters, inherited or its own, return the same
   * record with commands, since a command names the record it belongs to.
   *
   * @param type the declared type
   */
  @Rule.After(FileKeepsKeys.class)
  record CommandRecordsUnique(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<Declared> declared = Declared.declaredOn(type);
      if (declared.isEmpty()) {
        return Optional.empty();
      }
      Map<String, Declared> inherited = new LinkedHashMap<>();
      Declared.inheritedBy(type).forEach(parameter -> inherited.put(parameter.name(), parameter));
      Map<String, List<String>> bundles = new LinkedHashMap<>();
      Stream.concat(inherited.values().stream(), declared.stream()
          .filter(parameter -> !inherited.containsKey(parameter.name())))
          .filter(parameter -> parameter.type().type()
              .filter(each -> each.record() && each.methods().stream().anyMatch(method -> method.has(Command.class)))
              .isPresent())
          .forEach(parameter -> bundles.computeIfAbsent(parameter.type().qualified(), _ -> new ArrayList<>())
              .add(parameter.name()));
      return bundles.entrySet().stream()
          .filter(entry -> entry.getValue().size() > 1)
          .findFirst()
          .map(entry -> Reason.Declaration.of(CommandRecordsUnique.class, type.display(), """
              %1$s declares two parameters of %2$s, %3$s and %4$s, so a command on %2$s couldn't tell which it \
              changes.""", entry.getKey().substring(entry.getKey().lastIndexOf('.') + 1), entry.getValue().get(0),
              entry.getValue().get(1))
              .withFix(new Fix.Help("Give each its own record type.")));
    }
  }

  /**
   * Every default a type's parameters give lies within their bounds, those it
   * inherits and may override included, and a record's fields', checked at
   * load by calling each once, as the runner would for a Cat that sets none.
   *
   * @param type   the declared type
   * @param loaded the type, as loaded
   */
  record DefaultsWithinBounds(@NonNull Declaration.Type type, @NonNull Class<?> loaded) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      List<Declared> parameters = Stream.concat(Declared.declaredOn(type).stream(),
          Declared.inheritedBy(type).stream()).toList();
      if (parameters.isEmpty() || !loaded.isInterface()) {
        return Optional.empty();
      }
      Object defaults = Proxy.newProxyInstance(loaded.getClassLoader(), new Class<?>[] {loaded},
          (proxy, method, arguments) -> {
            if (method.isDefault()) {
              return InvocationHandler.invokeDefault(proxy, method, arguments);
            }
            throw new IllegalStateException(String.format("%s.%s gives no default.", loaded.getName(),
                method.getName()));
          });
      for (Declared parameter : parameters) {
        if (parameter.type().references()) {
          continue;
        }
        String name = String.format("%s.%s", type.display(), parameter.name());
        Object value;
        try {
          value = loaded.getMethod(parameter.name()).invoke(defaults);
        } catch (ReflectiveOperationException | RuntimeException exception) {
          throw new Violation(new Reason.Registry.Unreachable(name), exception);
        }
        Optional<Reason.Declaration> outside = within(name, parameter, value)
            .or(() -> value instanceof Record bundle ? bundled(bundle) : Optional.empty());
        if (outside.isPresent()) {
          return outside;
        }
      }
      return Optional.empty();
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
      Declaration.Type read = Declaration.of(bundle.getClass()).type();
      List<Declaration.Component> fields = read.components();
      RecordComponent[] components = bundle.getClass().getRecordComponents();
      for (int index = 0; index < components.length; index++) {
        Declaration.Component field = fields.get(index);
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
