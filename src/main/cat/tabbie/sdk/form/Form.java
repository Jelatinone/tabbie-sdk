package cat.tabbie.sdk.form;

import java.io.IOException;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.Set;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Refusal;
import cat.tabbie.sdk.tree.Shape;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * One shape read in a format, such as a file read as JSON or an archive read
 * as the entries it holds. A form is made from its shape by a {@link Factory},
 * through {@link Shape#as(Factory)}, and stays bound to it: chaining is the
 * norm, as in
 * {@code source.as(Archive::of).file("manifest.json").as(Json::of)}.
 * Making a form reads only what it needs to know the shape is in its format,
 * and refuses with a {@link Refusal} whose {@link Reason.Content} names the
 * shape and the form: {@link Reason.Content.Unreadable} when the shape is not
 * in the format, {@link Reason.Content.Malformed} when it is but is broken,
 * and {@link Reason.Content.Unsupported} when it uses what the form does not
 * read.
 *
 * <p>
 * A form reads a value from its shape, or, for an archive, is itself a
 * directory of {@link cat.tabbie.sdk.tree.Entry entries}. Forms are classes,
 * so typed forms extend general ones, as a pack's manifest extends JSON. The
 * SDK ships {@link Text}, the line view a
 * {@link cat.tabbie.sdk.revision.Revision.Diff Diff} reads through,
 * {@link Json} and {@link Archive}; other formats live in the modules that
 * read them. A form names the file extensions it reads with
 * {@link Extension}, so the shapes reading it name their files without one.
 */
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PROTECTED, makeFinal = true)
public abstract class Form {

  /**
   * The shape this form reads.
   */
  Shape shape;

  /**
   * Returns the shape this form reads.
   *
   * @return the shape
   */
  @NonNull
  public Shape shape() {
    return shape;
  }

  /**
   * Names the file extensions a form reads, without their dots. The first is
   * the one a file Tabbie creates in the form gets. A shape reading the form
   * names its file without the extension, and may ask for another one it
   * reads with {@code @Shaped(extension)}. A form reading a folder names
   * none.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.TYPE)
  public @interface Extension {

    /**
     * Returns the extensions the form reads, the one Tabbie writes first.
     *
     * @return the extensions, at least one, such as {@code json}
     */
    String[] value();
  }

  /**
   * Names the key a record component is kept under, in a file a shape keeps
   * the record in.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.RECORD_COMPONENT)
  public @interface Key {

    /**
     * Returns the key.
     *
     * @return the key, such as {@code server-port}
     */
    String value();
  }

  /**
   * A shape keeping a record in its file, key by key: each component of the
   * record, marked {@link Key}, is one key of the file. Core writes the
   * record's keys into the file before each run and reads them back on import
   * and stop. A key the file doesn't have takes the default the record's
   * constructor taking nothing gives, and keys the record doesn't name stay in
   * the file as they are. The shape reads a form keeping keys, such as
   * {@link Properties}.
   *
   * <p>
   * A component's value is written as text: a string as it is, a number or a
   * boolean as Java writes it, an enum by its lower-cased name. It is read back
   * the same way, an enum's name in any case.
   *
   * @param <Kept> the record kept
   */
  public interface Keyed<Kept extends Record> {

    /**
     * The types a keyed component may have, besides enums.
     */
    Set<Class<?>> TYPES = Set.of(String.class, boolean.class, Boolean.class, byte.class, Byte.class, short.class,
        Short.class, int.class, Integer.class, long.class, Long.class, float.class, Float.class, double.class,
        Double.class);

    /**
     * Reads a record from keys and their values.
     *
     * @param <Stored> the record's type
     * @param type     the record's type
     * @param values   the values by key, as a file holds them
     * @return the record, a key the values don't hold taking its default
     * @throws IllegalArgumentException when a value cannot be read as its
     *                                  component's type, or the record refuses
     *                                  what was read
     * @throws IllegalStateException    when the record has a component without
     *                                  {@link Key}, of a type no file keeps, or
     *                                  no constructor taking nothing, which the
     *                                  SDK's rules refuse when it compiles
     */
    static <Stored extends Record> Stored read(@NonNull Class<Stored> type, @NonNull Map<String, String> values) {
      RecordComponent[] components = type.getRecordComponents();
      try {
        Stored defaults = type.getConstructor().newInstance();
        Object[] arguments = new Object[components.length];
        for (int index = 0; index < components.length; index++) {
          RecordComponent component = components[index];
          String key = key(component);
          arguments[index] = values.containsKey(key)
              ? parse(component.getType(), values.get(key), key)
              : component.getAccessor().invoke(defaults);
        }
        return type.getDeclaredConstructor(Stream.of(components).map(RecordComponent::getType)
            .toArray(Class<?>[]::new)).newInstance(arguments);
      } catch (InvocationTargetException exception) {
        if (exception.getCause() instanceof IllegalArgumentException refused) {
          throw refused;
        }
        throw new IllegalStateException(String.format("%s could not be made.", type.getName()), exception);
      } catch (ReflectiveOperationException exception) {
        throw new IllegalStateException(String.format("""
            %s has no constructor taking nothing that core can call, so a key a file doesn't have has no \
            default.""", type.getName()), exception);
      }
    }

    /**
     * Writes a record as keys and their values.
     *
     * @param kept the record
     * @return the values by key, in the record's component order, without
     *         the keys of components that hold nothing
     * @throws IllegalStateException when the record has a component without
     *                               {@link Key}, which the SDK's rules refuse
     *                               when it compiles
     */
    static SequencedMap<String, String> write(@NonNull Record kept) {
      SequencedMap<String, String> values = new LinkedHashMap<>();
      for (RecordComponent component : kept.getClass().getRecordComponents()) {
        Object value;
        try {
          value = component.getAccessor().invoke(kept);
        } catch (ReflectiveOperationException exception) {
          throw new IllegalStateException(String.format("%s.%s could not be read.", kept.getClass().getName(),
              component.getName()), exception);
        }
        if (value != null) {
          values.put(key(component), value instanceof Enum<?> constant
              ? constant.name().toLowerCase(Locale.ROOT)
              : String.valueOf(value));
        }
      }
      return Collections.unmodifiableSequencedMap(values);
    }

    /**
     * Returns the key a component is kept under.
     */
    private static String key(RecordComponent component) {
      return Optional.ofNullable(component.getAnnotation(Key.class))
          .map(Key::value)
          .orElseThrow(() -> new IllegalStateException(String.format(
              "%s.%s has no @Form.Key, so it has no key to be kept under.",
              component.getDeclaringRecord().getName(), component.getName())));
    }

    /**
     * Reads one value as its component's type.
     */
    private static Object parse(Class<?> type, String text, String key) {
      if (type == String.class) {
        return text;
      }
      String word = text.strip();
      if (type.isEnum()) {
        return Stream.of(type.getEnumConstants())
            .map(Enum.class::cast)
            .filter(constant -> constant.name().equalsIgnoreCase(word))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(String.format(
                "The key %s holds \"%s\", which isn't one of %s.", key, text, String.join(", ",
                    Stream.of(type.getEnumConstants()).map(constant -> ((Enum<?>) constant).name()
                        .toLowerCase(Locale.ROOT)).toList()))));
      }
      if (type == boolean.class || type == Boolean.class) {
        if (word.equalsIgnoreCase("true") || word.equalsIgnoreCase("false")) {
          return Boolean.parseBoolean(word);
        }
        throw new IllegalArgumentException(String.format("The key %s holds \"%s\", which isn't true or false.",
            key, text));
      }
      try {
        if (type == int.class || type == Integer.class) {
          return Integer.parseInt(word);
        }
        if (type == long.class || type == Long.class) {
          return Long.parseLong(word);
        }
        if (type == short.class || type == Short.class) {
          return Short.parseShort(word);
        }
        if (type == byte.class || type == Byte.class) {
          return Byte.parseByte(word);
        }
        if (type == double.class || type == Double.class) {
          return Double.parseDouble(word);
        }
        if (type == float.class || type == Float.class) {
          return Float.parseFloat(word);
        }
      } catch (NumberFormatException exception) {
        throw new IllegalArgumentException(String.format("The key %s holds \"%s\", which isn't a %s.", key, text,
            type.getSimpleName().toLowerCase(Locale.ROOT)), exception);
      }
      throw new IllegalStateException(String.format("The key %s is a %s, which no file keeps as text.", key,
          type.getName()));
    }
  }

  /**
   * Makes a form from a shape, such as {@code Json::of}.
   *
   * @param <Interpreted> the form's type
   */
  @FunctionalInterface
  public interface Factory<Interpreted extends Form> {

    /**
     * Reads a shape in this factory's form.
     *
     * @param shape the shape to read
     * @return the form, bound to the shape
     * @throws Refusal     with a {@link Reason.Content} when the shape is not
     *                     in the form, or is but cannot be read
     * @throws IOException when the shape cannot be read
     */
    @NonNull
    Interpreted of(@NonNull Shape shape) throws IOException;
  }
}
