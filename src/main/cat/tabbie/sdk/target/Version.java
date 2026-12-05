package cat.tabbie.sdk.target;

import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import lombok.NonNull;

/**
 * One version of a line, as the line's author writes it: read from its id, and
 * ordered by the line's own code. A line is a type implementing this, usually a
 * record, named by the {@link cat.tabbie.sdk.catalog.Catalog @Catalog} on a
 * distribution, or on a declaration whose {@code @Applies} bounds versions. It
 * reads an id with a public constructor taking it, which throws
 * {@link IllegalArgumentException} when the text isn't one of its versions, and
 * orders two of its versions with {@link #compareTo}. Which versions exist is
 * not its concern: any id it reads is one.
 *
 * @param <Self> the line's own type
 */
public interface Version<Self extends Version<Self>> extends Comparable<Self> {

  /**
   * Returns the version's id, as its line writes it.
   *
   * @return the id, such as {@code 2.4.1}
   */
  @NonNull
  String id();

  /**
   * Compares this version with another of its line, whatever type the other
   * is known by, in the line's own order.
   *
   * @param other the other version
   * @return negative, zero or positive as this version comes before, with or
   *         after the other
   * @throws IllegalArgumentException when the other is a version of another
   *                                  line
   */
  @SuppressWarnings("unchecked")
  default int order(@NonNull Version<?> other) {
    if (getClass() != other.getClass()) {
      throw new IllegalArgumentException(String.format("%s and %s are versions of different lines, %s and %s.", id(),
          other.id(), getClass().getSimpleName(), other.getClass().getSimpleName()));
    }
    return compareTo((Self) other);
  }

  /**
   * Reads an id as a version of a line, through the line's public
   * constructor taking it.
   *
   * @param line the line's version type
   * @param id   the id
   * @return the version
   * @throws IllegalArgumentException when the line reads no such version,
   *                                  saying why
   * @throws IllegalStateException    when the line has no public constructor
   *                                  taking an id, or fails otherwise
   */
  static Version<?> read(@NonNull Class<? extends Version<?>> line, @NonNull String id) {
    try {
      return line.getConstructor(String.class).newInstance(id);
    } catch (InvocationTargetException exception) {
      if (exception.getCause() instanceof IllegalArgumentException refused) {
        throw refused;
      }
      throw new IllegalStateException(String.format("%s failed to read %s.", line.getSimpleName(), id),
          exception.getCause());
    } catch (ReflectiveOperationException exception) {
      throw new IllegalStateException(String.format("%s has no public constructor taking a version's id.",
          line.getSimpleName()), exception);
    }
  }

  /**
   * A release number of any number of parts, compared part by part, an absent
   * part ordering first: {@code 2.4} comes before {@code 2.4.1}, and
   * {@code 2.4.10.3} has four parts.
   *
   * @param parts the number's parts, at least one, none negative
   */
  record Number(@NonNull List<Integer> parts) implements Comparable<Number> {

    private static final Pattern LEADING = Pattern.compile("^\\d+(?:\\.\\d+)+");

    /**
     * Copies the parts, and checks there is one and none is negative.
     *
     * @throws IllegalArgumentException when there are no parts, or one is
     *                                  negative
     */
    public Number {
      parts = List.copyOf(parts);
      if (parts.isEmpty() || parts.stream().anyMatch(part -> part < 0)) {
        throw new IllegalArgumentException("A release number has at least one part, and none is negative.");
      }
    }

    /**
     * Parses a release number exactly, such as {@code 2.4.1}.
     *
     * @param text the number's text
     * @return the number
     * @throws IllegalArgumentException when the text is not parts of digits
     *                                  joined by dots
     */
    public static Number parse(@NonNull String text) {
      if (!text.matches("\\d+(?:\\.\\d+)*")) {
        throw new IllegalArgumentException(String.format("%s is not a release number such as 2.4.1.", text));
      }
      return new Number(Arrays.stream(text.split("\\.")).map(Integer::parseInt).toList());
    }

    /**
     * Reads the dotted release number an identifier begins with, such as
     * {@code 2.4.1} in {@code 2.4.1-rc1}. An identifier beginning with no
     * dotted number, such as a dated build, gives none.
     *
     * @param id a version identifier
     * @return the number it begins with, or empty when it begins with no
     *         dotted number
     */
    public static Optional<Number> of(@NonNull String id) {
      Matcher matcher = LEADING.matcher(id);
      return matcher.find() ? Optional.of(parse(matcher.group())) : Optional.empty();
    }

    @Override
    public int compareTo(@NonNull Number other) {
      return IntStream.range(0, Math.max(parts.size(), other.parts.size()))
          .map(position -> Comparator.<Integer>naturalOrder().compare(part(position), other.part(position)))
          .filter(comparison -> comparison != 0)
          .findFirst()
          .orElse(0);
    }

    /**
     * Returns the number's text: its parts joined by dots.
     *
     * @return such as {@code 2.4.1}
     */
    @Override
    public String toString() {
      return parts.stream().map(String::valueOf).collect(Collectors.joining("."));
    }

    /**
     * Returns one part, an absent one ordering first.
     *
     * @param position the part's position, from zero
     * @return the part, or -1 when it is absent
     */
    private Integer part(int position) {
      return position < parts.size() ? parts.get(position) : -1;
    }
  }
}
