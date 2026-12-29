package cat.tabbie.sdk.form;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Refusal;
import cat.tabbie.sdk.tree.Shape;
import cat.tabbie.sdk.tree.Source;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * A file of keys and values in Java's {@code .properties} syntax, such as a
 * game server's keyed settings file: comments, blank lines,
 * continuation lines, and keys separated from values by {@code =},
 * {@code :} or space, with escapes read as {@code java.util.Properties}
 * reads them. It keeps the file's text as it is, so writing keys back changes
 * only their own lines: other keys, comments, order and line endings stay.
 *
 * <p>
 * The text is read as UTF-8, or as ISO-8859-1, {@code java.util.Properties}'
 * own charset, when its bytes are not UTF-8, and it is written back in the
 * charset it was read in, so a file never changes encoding behind the program
 * reading it. A shape's {@link cat.tabbie.sdk.metatabbie.Parameter parameters}
 * are kept in it, key by key: a value is written as text, a string as it is,
 * a number or a boolean as Java writes it and an enum by its lower-cased
 * name, and read back the same way, an enum's name in any case.
 */
@Form.Extension({"properties", "txt"})
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public final class Properties extends Form {

  Charset charset;

  String text;

  List<Entry> entries;

  /**
   * One key's line, where it lies in the text.
   *
   * @param key   the key
   * @param value the value
   * @param start where its line starts in the text
   * @param end   where its line ends, before its line break
   */
  private record Entry(String key, String value, int start, int end) {
  }

  /**
   * Makes a properties file from what it was read from.
   *
   * @param shape   the file it was read from
   * @param charset the charset its text is in
   * @param text    its text, as read
   * @param entries each key's line in the text
   */
  private Properties(Shape shape, Charset charset, String text, List<Entry> entries) {
    super(shape);
    this.charset = charset;
    this.text = text;
    this.entries = List.copyOf(entries);
  }

  /**
   * Reads a file of keys and values.
   *
   * @param shape the file to read
   * @return the file's keys and values
   * @throws Refusal     with {@link Reason.Content.Unreadable} when the shape
   *                     is not a file, or {@link Reason.Content.Malformed} when
   *                     a line holds a malformed escape
   * @throws IOException when the file cannot be read
   */
  @Form.Auto
  public static Properties of(@NonNull Shape shape) throws IOException {
    if (!(shape instanceof Shape.File file)) {
      throw new Refusal(new Reason.Content.Unreadable(shape, Properties.class));
    }
    byte[] bytes = file.bytes();
    Charset charset = StandardCharsets.UTF_8;
    String text;
    try {
      text = charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
    } catch (CharacterCodingException exception) {
      charset = StandardCharsets.ISO_8859_1;
      text = new String(bytes, charset);
    }
    return new Properties(shape, charset, text, entries(shape, text));
  }

  /**
   * Returns the charset the file was read in, and is written back in.
   *
   * @return UTF-8, or ISO-8859-1 when the file's bytes were not UTF-8
   */
  @NonNull
  public Charset charset() {
    return charset;
  }

  /**
   * Returns every key's value, in the order the keys first appear. A key
   * written twice has its last value, as {@code java.util.Properties} reads
   * it.
   *
   * @return the values by key, empty when the file has none
   */
  @NonNull
  public SequencedMap<String, String> values() {
    SequencedMap<String, String> values = new LinkedHashMap<>();
    entries.forEach(entry -> values.put(entry.key(), entry.value()));
    return Collections.unmodifiableSequencedMap(values);
  }

  /**
   * Writes keys into the file, as a source of the file's name: a key there
   * already has its last line rewritten in place, and a new key is added at
   * the end. Every other line stays as it was.
   *
   * @param values the values to write, by key: text as it is, any other
   *               value as text, as this file keeps it
   * @return the file with those keys written
   */
  @NonNull
  public Source.File with(@NonNull Map<String, ?> values) {
    Map<String, Entry> last = new LinkedHashMap<>();
    entries.forEach(entry -> last.put(entry.key(), entry));
    List<Entry> replaced = values.keySet().stream()
        .filter(last::containsKey)
        .map(last::get)
        .sorted(Comparator.comparingInt(Entry::start).reversed())
        .toList();
    StringBuilder written = new StringBuilder(text);
    for (Entry entry : replaced) {
      written.replace(entry.start(), entry.end(), line(entry.key(), text(values.get(entry.key()))));
    }
    String separator = text.contains("\r\n") ? "\r\n" : "\n";
    values.forEach((key, value) -> {
      if (!last.containsKey(key)) {
        if (!written.isEmpty() && written.charAt(written.length() - 1) != '\n') {
          written.append(separator);
        }
        written.append(line(key, text(value))).append(separator);
      }
    });
    return Source.of(shape.name(), written.toString().getBytes(charset));
  }

  /**
   * Reads one key's value as a type a parameter may be.
   *
   * @param <Value> the value's type
   * @param key     the key
   * @param type    the value's type: one of
   *                {@link cat.tabbie.sdk.metatabbie.Parameter#TYPES}, or an
   *                enum
   * @return the value, or empty when the file doesn't have the key
   * @throws Refusal                  with {@link Reason.Content.Malformed}
   *                                  when the value cannot be read as the
   *                                  type
   * @throws IllegalArgumentException when the type is not one a file keeps
   *                                  as text
   */
  @NonNull
  public <Value> Optional<Value> value(@NonNull String key, @NonNull Class<Value> type) throws Refusal {
    String text = values().get(key);
    if (text == null) {
      return Optional.empty();
    }
    try {
      @SuppressWarnings("unchecked")
      Value read = (Value) parse(type, text, key);
      return Optional.of(read);
    } catch (NumberFormatException exception) {
      throw new Refusal(new Reason.Content.Malformed(shape, Properties.class, String.format(
          "The key %s holds \"%s\", which isn't a %s.", key, text, type.getSimpleName().toLowerCase(Locale.ROOT))),
          exception);
    } catch (IllegalStateException exception) {
      throw new Refusal(new Reason.Content.Malformed(shape, Properties.class, exception.getMessage()), exception);
    }
  }

  /**
   * Writes a value as this file keeps it: text as it is, an enum by its
   * lower-cased name, and anything else as Java writes it.
   *
   * @param value the value
   * @return the value as text
   */
  private static String text(Object value) {
    return value instanceof Enum<?> constant ? constant.name().toLowerCase(Locale.ROOT) : String.valueOf(value);
  }

  /**
   * Reads one value as a type a parameter may be.
   *
   * @param type the type to read it as
   * @param text the value as written
   * @param key  its key, as a message names it
   * @return the value, of that type
   * @throws NumberFormatException    when a number cannot be read
   * @throws IllegalStateException    when the text is no constant of an enum,
   *                                  or neither true nor false for a boolean
   * @throws IllegalArgumentException when the type is not one a file keeps as
   *                                  text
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
          .orElseThrow(() -> new IllegalStateException(String.format(
              "The key %s holds \"%s\", which isn't one of %s.", key, text, String.join(", ",
                  Stream.of(type.getEnumConstants()).map(constant -> ((Enum<?>) constant).name()
                      .toLowerCase(Locale.ROOT)).toList()))));
    }
    if (type == boolean.class || type == Boolean.class) {
      if (word.equalsIgnoreCase("true") || word.equalsIgnoreCase("false")) {
        return Boolean.parseBoolean(word);
      }
      throw new IllegalStateException(String.format("The key %s holds \"%s\", which isn't true or false.", key,
          text));
    }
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
    throw new IllegalArgumentException(String.format("A %s is no type a file keeps as text.", type.getName()));
  }

  /**
   * Writes one key and value as one line, escaped as
   * {@code java.util.Properties} escapes them: in ISO-8859-1, every character
   * outside it as a Unicode escape.
   *
   * @param key   the key
   * @param value the value, as text
   * @return the line, without its line break
   */
  private String line(String key, String value) {
    java.util.Properties single = new java.util.Properties();
    single.setProperty(key, value);
    String stored;
    try {
      if (charset.equals(StandardCharsets.ISO_8859_1)) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        single.store(bytes, null);
        stored = bytes.toString(StandardCharsets.ISO_8859_1);
      } else {
        StringWriter writer = new StringWriter();
        single.store(writer, null);
        stored = writer.toString();
      }
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
    return stored.lines().filter(each -> !each.startsWith("#")).findFirst().orElseThrow();
  }

  /**
   * Finds every key's line in the text: each logical line, joined across
   * continuation lines, that is neither blank nor a comment.
   *
   * @param shape the file, as a refusal names it
   * @param text  the file's text
   * @return the keys' lines, in order
   * @throws Refusal when a line can't be read
   */
  private static List<Entry> entries(Shape shape, String text) throws Refusal {
    List<Entry> entries = new ArrayList<>();
    int position = 0;
    while (position < text.length()) {
      int start = position;
      int end = lineEnd(text, position);
      String first = text.substring(position, end).stripLeading();
      boolean comment = first.isEmpty() || first.startsWith("#") || first.startsWith("!");
      position = nextLine(text, end);
      while (!comment && continues(text.substring(start, end)) && position < text.length()) {
        end = lineEnd(text, position);
        position = nextLine(text, end);
      }
      if (!comment) {
        entries.add(entry(shape, text, start, end));
      }
    }
    return entries;
  }

  /**
   * Reads one key's logical line as {@code java.util.Properties} reads it.
   *
   * @param shape the file, as a refusal names it
   * @param text  the file's text
   * @param start where the line starts
   * @param end   where it ends, past its continuation lines
   * @return the key's line
   * @throws Refusal when the line can't be read
   */
  private static Entry entry(Shape shape, String text, int start, int end) throws Refusal {
    String line = text.substring(start, end);
    java.util.Properties read = new java.util.Properties();
    try {
      read.load(new StringReader(line));
    } catch (IllegalArgumentException | IOException exception) {
      throw new Refusal(new Reason.Content.Malformed(shape, Properties.class, String.format(
          "Its line \"%s\" holds a malformed escape.", line.strip())), exception);
    }
    String key = read.stringPropertyNames().iterator().next();
    return new Entry(key, read.getProperty(key), start, end);
  }

  /**
   * Finds where the physical line starting at a position ends, before its
   * line break.
   *
   * @param text     the file's text
   * @param position where the line starts
   * @return where its line break is, or the text's end
   */
  private static int lineEnd(String text, int position) {
    int end = position;
    while (end < text.length() && text.charAt(end) != '\n' && text.charAt(end) != '\r') {
      end++;
    }
    return end;
  }

  /**
   * Finds where the next physical line starts, past a line break.
   *
   * @param text the file's text
   * @param end  where a line ends, at its line break
   * @return where the next line starts, or the text's end
   */
  private static int nextLine(String text, int end) {
    int next = end;
    if (next < text.length() && text.charAt(next) == '\r') {
      next++;
    }
    if (next < text.length() && text.charAt(next) == '\n') {
      next++;
    }
    return next;
  }

  /**
   * Whether a line continues on the next: it ends in an odd number of
   * backslashes.
   *
   * @param line the line, without its line break
   * @return true when it does
   */
  private static boolean continues(String line) {
    int backslashes = 0;
    while (backslashes < line.length() && line.charAt(line.length() - 1 - backslashes) == '\\') {
      backslashes++;
    }
    return backslashes % 2 == 1;
  }
}
