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
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.form.Properties;
import cat.tabbie.sdk.moment.Change;
import cat.tabbie.sdk.moment.Command;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Registry;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
import cat.tabbie.sdk.shape.Layout;
import cat.tabbie.sdk.shape.Untracked;
import lombok.NonNull;

/**
 * Marks a value users set: a parameter. It sits on a default method that
 * takes nothing, of a shape whose file keeps keys, such as
 * {@link cat.tabbie.sdk.form.Properties}, of a distribution, or of a Collar
 * kind. The method's body gives the default; once the Cat is set, the method
 * answers its value instead, from the Collar, then the Coat, then the
 * default. In a file, the parameter is written under its key before each run
 * and read back on import; elsewhere it is kept on the Coat, or on each
 * Collar for a Collar kind's.
 *
 * <p>
 * A parameter is a string, a number, a boolean or an enum, a record, or a
 * list of those or of records, outside a file. A record's fields carrying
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
@Ruled(Parameter.Check.class)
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
   * The rules of {@code @Parameter}: a parameter is a default method taking
   * nothing, of a shape whose file keeps keys, a distribution or a Collar kind,
   * kept under a registered owner, of a type a parameter can be, bounded only
   * as a number, the right way round; a record marks a field users set, and a
   * lone one names no key; an override takes its key and bounds from the
   * original; and no two share a key.
   */
  final class Check implements Rule {

    /**
     * Makes the rule, as {@link Rule} does, once, by this constructor.
     */
    public Check() {
    }

    @Override
    public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
      return parameters(declaration);
    }

    /**
     * Checks every default a type's parameters give lies within their bounds,
     * those it inherits and may override included, and a record's fields', by
     * calling each once, as the runner would for a Cat that sets none.
     */
    @Override
    public Stream<Reason> load(@NonNull Class<?> type, @NonNull Declaration declaration, @NonNull Registry registry) {
      List<Declaration.Parameter> parameters = Stream.concat(declaration.parameters().stream(),
          declaration.inherited().stream()).toList();
      if (parameters.isEmpty() || !type.isInterface()) {
        return Stream.empty();
      }
      Object defaults = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
          (proxy, method, arguments) -> {
            if (method.isDefault()) {
              return InvocationHandler.invokeDefault(proxy, method, arguments);
            }
            throw new IllegalStateException(String.format("%s.%s gives no default.", type.getName(),
                method.getName()));
          });
      List<Reason> refusals = new ArrayList<>();
      for (Declaration.Parameter parameter : parameters) {
        String name = String.format("%s.%s", declaration.type().display(), parameter.name());
        Object value;
        try {
          value = type.getMethod(parameter.name()).invoke(defaults);
        } catch (ReflectiveOperationException | RuntimeException exception) {
          throw new Violation(new Reason.Registry.Unreachable(name), exception);
        }
        within(name, parameter, value).ifPresent(refusals::add);
        if (value instanceof Record bundle) {
          Declaration.Type read = Declaration.of(bundle.getClass()).type();
          List<Declaration.Component> fields = read.components();
          RecordComponent[] components = bundle.getClass().getRecordComponents();
          for (int index = 0; index < components.length; index++) {
            Declaration.Component field = fields.get(index);
            Optional<Declaration.Parameter> part = field.annotation(Parameter.class)
                .map(written -> Declaration.Parameter.of(field.name(), field.type(), written));
            if (part.isEmpty()) {
              continue;
            }
            String within = String.format("%s.%s", read.display(), field.name());
            try {
              within(within, part.get(), components[index].getAccessor().invoke(bundle)).ifPresent(refusals::add);
            } catch (ReflectiveOperationException exception) {
              throw new Violation(new Reason.Registry.Unreachable(within), exception);
            }
          }
        }
      }
      return refusals.stream();
    }

    /**
     * Refuses a number outside its parameter's bounds.
     *
     * @param name      the parameter or field, as a refusal names it
     * @param parameter the parameter, with its bounds
     * @param value     its default
     * @return the refusal, or empty when the default lies within its bounds
     */
    private static Optional<Reason> within(String name, Declaration.Parameter parameter, Object value) {
      return value instanceof Number number
          && (number.doubleValue() < parameter.min() || number.doubleValue() > parameter.max())
              ? Optional.of(new Refusal.Outbound(name, String.valueOf(value), parameter.bounds()))
              : Optional.empty();
    }

    private static final String WHERE = "a shape whose file keeps keys, a distribution or a Collar kind";

    /**
     * A parameter is a default method taking nothing, of a shape whose file
     * keeps keys, a distribution or a Collar kind, kept with its Cat under a
     * registered owner, of a type a parameter can be, bounded only as a
     * number, the right way round; a record marks a field users set, and a
     * lone one names no key, since it is kept under the parameter's; an
     * override takes its key and bounds from the original; and no two share a
     * key.
     *
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    private static Stream<Reason.Declaration> parameters(Declaration declaration) {
      Declaration.Type type = declaration.type();
      List<Declaration.Method> declared = type.record()
          ? List.of()
          : type.methods().stream()
              .filter(method -> method.has(Parameter.class) && !method.has(Change.After.class))
              .toList();
      if (declared.isEmpty()) {
        return Stream.empty();
      }
      String name = type.display();
      boolean file = new Layout(declaration).kind().filter(Layout.Kind.FILE::equals).isPresent();
      if (!file && !type.is(Distribution.class) && !type.is(Collar.class)) {
        return Stream.of(new Reason.Declaration.Displaced(name, "Parameter", WHERE));
      }
      Optional<Declaration.Type> form = new Layout(declaration).form();
      if (file && form.filter(each -> each.is(Properties.class)).isEmpty()) {
        return Stream.of(new Refusal.Keyless(name, form.map(Declaration.Type::name)));
      }
      List<Reason.Declaration> refusals = new ArrayList<>();
      if (type.has(Untracked.class)) {
        refusals.add(new Refusal.Aside(name));
      }
      if (declaration.key().isEmpty()) {
        refusals.add(new Reason.Declaration.Ownerless(name));
      }
      Map<String, Declaration.Parameter> inherited = new LinkedHashMap<>();
      declaration.inherited().forEach(parameter -> inherited.put(parameter.name(), parameter));
      Map<String, List<String>> keys = new LinkedHashMap<>();
      inherited.values().forEach(parameter -> keys.computeIfAbsent(parameter.key(), _ -> new ArrayList<>())
          .add(parameter.name()));
      for (Declaration.Method method : declared) {
        Declaration.Parameter parameter = Declaration.Parameter.of(method.name(), method.returns(),
            method.annotation(Parameter.class).orElseThrow());
        String at = String.format("%s.%s", name, parameter.name());
        if (inherited.containsKey(parameter.name())) {
          refusals.add(new Refusal.Restated(at, inherited.get(parameter.name()).key()));
          continue;
        }
        if (method.abstracted()) {
          refusals.add(new Refusal.Defaultless(at));
        } else if (!method.defaulted() || !method.arguments().isEmpty()) {
          refusals.add(new Reason.Declaration.Unfit(at, "Parameter",
              "is a default method of an interface that takes nothing, whose body gives the default"));
        }
        refusals.addAll(field(at, parameter, file, false));
        keys.computeIfAbsent(parameter.key(), _ -> new ArrayList<>()).add(parameter.name());
        Optional<Declaration.Type> record = parameter.type().type().filter(Declaration.Type::record);
        if (record.isEmpty()) {
          continue;
        }
        List<Declaration.Component> set = record.get().fields();
        if (set.isEmpty()) {
          refusals.add(new Refusal.Unset(at, record.get().name()));
          continue;
        }
        if (set.size() == 1) {
          Declaration.Component lone = set.getFirst();
          String within = String.format("%s.%s", record.get().display(), lone.name());
          lone.annotation(Parameter.class)
              .flatMap(written -> written.string("value"))
              .ifPresent(key -> refusals.add(new Refusal.Moot(within, key)));
          refusals.addAll(field(within, Declaration.Parameter.of(lone.name(), lone.type(),
              lone.annotation(Parameter.class).orElseThrow()), file, true));
          continue;
        }
        Map<String, List<String>> fields = file ? keys : new LinkedHashMap<>();
        for (Declaration.Component component : set) {
          String within = String.format("%s.%s", record.get().display(), component.name());
          Declaration.Parameter part = Declaration.Parameter.of(component.name(), component.type(),
              component.annotation(Parameter.class).orElseThrow());
          refusals.addAll(field(within, part, file, true));
          fields.computeIfAbsent(part.key(), _ -> new ArrayList<>()).add(part.name());
        }
        if (!file) {
          repeated(record.get().display(), fields).ifPresent(refusals::add);
        }
      }
      repeated(name, keys).ifPresent(refusals::add);
      Map<String, List<String>> bundles = new LinkedHashMap<>();
      Stream.concat(inherited.values().stream(), declared.stream()
          .filter(method -> !inherited.containsKey(method.name()))
          .map(method -> Declaration.Parameter.of(method.name(), method.returns(),
              method.annotation(Parameter.class).orElseThrow())))
          .filter(parameter -> parameter.type().type()
              .filter(each -> each.record() && each.methods().stream().anyMatch(method -> method.has(Command.class)))
              .isPresent())
          .forEach(parameter -> bundles.computeIfAbsent(parameter.type().qualified(), _ -> new ArrayList<>())
              .add(parameter.name()));
      bundles.entrySet().stream()
          .filter(entry -> entry.getValue().size() > 1)
          .findFirst()
          .ifPresent(entry -> refusals.add(new Refusal.Paired(name,
              entry.getKey().substring(entry.getKey().lastIndexOf('.') + 1), entry.getValue().get(0),
              entry.getValue().get(1))));
      return refusals.stream();
    }

    /**
     * A parameter, or a record's field, has a type a parameter can be, and is
     * bounded only as a number, the right way round.
     *
     * @param at        the parameter or field, as a refusal names it
     * @param parameter the parameter or field, as declared
     * @param file      whether it is kept in a file, which keeps no lists
     * @param within    whether it is a record's field, which holds no bundle
     * @return every refusal, empty when it passes
     */
    private static List<Reason.Declaration> field(String at, Declaration.Parameter parameter, boolean file,
        boolean within) {
      List<Reason.Declaration> refusals = new ArrayList<>();
      Declaration.Use type = parameter.type();
      String shown = type.type().map(Declaration.Type::name).orElse(type.qualified());
      if (!type.worded(file, within)) {
        refusals.add(new Reason.Declaration.Unworded(at, shown, file));
      }
      if (parameter.bounded() && !type.numeric()) {
        refusals.add(new Refusal.Unmeasured(at, shown));
      } else if (parameter.min() > parameter.max()) {
        refusals.add(new Refusal.Reversed(at, parameter.bounds()));
      }
      return refusals;
    }

    /**
     * Refuses the first key two parameters share.
     *
     * @param name the declaration, as a refusal names it
     * @param keys the names declaring each key
     * @return the refusal, or empty when no two share a key
     */
    private static Optional<Reason.Declaration> repeated(String name, Map<String, List<String>> keys) {
      return keys.entrySet().stream()
          .filter(entry -> !entry.getKey().isEmpty() && entry.getValue().size() > 1)
          .findFirst()
          .map(entry -> new Refusal.Repeated(name, entry.getKey(), entry.getValue().get(0),
              entry.getValue().get(1)));
    }
  }

  /**
   * Why a declaration breaks these rules.
   */
  sealed interface Refusal extends Reason.Declaration {

    /**
     * A file shape declaring parameters, though its form keeps no keys.
     *
     * @param declaration the shape
     * @param form        the form it reads, or empty when it reads none
     */
    record Keyless(@NonNull String declaration, @NonNull Optional<String> form) implements Refusal {

      @Override
      public String message() {
        return form
            .map(reads -> String.format("""
                %s declares parameters, but its form, %s, keeps no keys. Read the file as Properties.""",
                declaration, reads))
            .orElseGet(() -> String.format("""
                %s declares parameters, but reads no form. Make it a Shaped.File.Of<Properties>.""",
                declaration));
      }
    }

    /**
     * A parameter of a record type marking no field users set.
     *
     * @param declaration the method, within its type
     * @param record      the record type
     */
    record Unset(@NonNull String declaration, @NonNull String record) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s is a %s, but none of %s's fields carries @Parameter, so users set nothing in it. Mark the fields \
            users set with @Parameter.""", declaration, record, record);
      }
    }

    /**
     * A key named on a record's lone field users set, which is kept under its
     * parameter's key, so the key is never used.
     *
     * @param declaration the field, within its record
     * @param key         the key it names
     */
    record Moot(@NonNull String declaration, @NonNull String key) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s names the key %s, but it's its record's only field users set, so it's kept under its parameter's \
            key and %s is never used. Write @Parameter without a key.""", declaration, key, key);
      }
    }

    /**
     * Two parameters under one key: in one type and what it extends, in a
     * file together with a bundle's fields, or within one bundle.
     *
     * @param declaration the type or bundle
     * @param key         the key they share
     * @param first       the first under it
     * @param second      the second under it
     */
    record Repeated(@NonNull String declaration, @NonNull String key, @NonNull String first, @NonNull String second)
        implements Refusal {

      @Override
      public String message() {
        return String.format("%s keeps %s and %s under one key, %s. Give each its own key.", declaration, first,
            second, key);
      }
    }

    /**
     * A parameter with no default: an abstract method, with no body to give
     * one.
     *
     * @param declaration the method, within its type
     */
    record Defaultless(@NonNull String declaration) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s is a parameter with no default. Make it a default method whose body returns the default.""",
            declaration);
      }
    }

    /**
     * A type declaring parameters set aside in the Bed, though a Cat's
     * parameters travel with it.
     *
     * @param declaration the type
     */
    record Aside(@NonNull String declaration) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s declares parameters, so it can't be @Untracked: a Cat's parameters travel with it, not with its \
            Bed. Remove @Untracked.""", declaration);
      }
    }

    /**
     * Bounds on a parameter, or a bundle's field, that isn't a number.
     *
     * @param declaration the method or field, within its type
     * @param type        its type
     */
    record Unmeasured(@NonNull String declaration, @NonNull String type) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s names a min or a max, but its type, %s, isn't a number. Bound only numbers, or remove the \
            bounds.""", declaration, type);
      }
    }

    /**
     * Bounds that run backwards: a min above the max.
     *
     * @param declaration the method or field, within its type
     * @param bounds      its bounds, as written
     */
    record Reversed(@NonNull String declaration, @NonNull String bounds) implements Refusal {

      @Override
      public String message() {
        return String.format("%s's bounds, %s, run backwards. Swap its min and max.", declaration, bounds);
      }
    }

    /**
     * An override of a parameter that writes {@code @Parameter} again, though
     * it takes its key and bounds from the original.
     *
     * @param declaration the override, within its type
     * @param key         the original's key
     */
    record Restated(@NonNull String declaration, @NonNull String key) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s overrides the parameter %s, so it takes its key and bounds from there. Remove @Parameter, and \
            change only the default.""", declaration, key);
      }
    }

    /**
     * A parameter, or a bundle's field, whose default lies outside its
     * bounds. Only the registry finds it, since it calls the default.
     *
     * @param declaration the method or field, within its type
     * @param value       the default, as text
     * @param bounds      its bounds, as written
     */
    record Outbound(@NonNull String declaration, @NonNull String value, @NonNull String bounds)
        implements Refusal {

      @Override
      public String message() {
        return String.format("%s defaults to %s, outside its bounds, %s. Give it a default within them.",
            declaration, value, bounds);
      }
    }

    /**
     * Two parameters of one record type with commands in one type, so a
     * command on the record couldn't say which it changes.
     *
     * @param declaration the type
     * @param bundle      the record type
     * @param first       the first parameter
     * @param second      the second parameter
     */
    record Paired(@NonNull String declaration, @NonNull String bundle, @NonNull String first, @NonNull String second)
        implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s declares two parameters of %s, %s and %s, so a command on %s couldn't tell which it changes. Give \
            each its own record type.""", declaration, bundle, first, second, bundle);
      }
    }
  }

}
