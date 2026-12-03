package cat.tabbie.sdk.target;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import cat.tabbie.sdk.catalog.Catalog;
import lombok.NonNull;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * One version of a game, as a {@link Catalog} lists it: its identifier, the
 * release number bounds read it by, the channel it was published on, and when
 * it was released. A catalog's order is the order of its versions, so versions
 * carry no ordering of their own beyond their numbers.
 *
 * @param id          the version's identifier, unqualified, such as
 *                    {@code 1.21.4}, {@code 24w14a} or {@code 1.26.66.1}
 * @param number      the release number bounds read it by, or empty when it
 *                    has none, such as a very early build
 * @param channel     the channel it was published on, in the catalog's own
 *                    words, such as {@code release} or {@code snapshot}
 * @param releaseDate when it was released, or empty when unknown
 */
public record Version(
    @NonNull String id,
    @NonNull Optional<Number> number,
    @NonNull String channel,
    @NonNull Optional<Instant> releaseDate) {

  /**
   * Normalizes the identifier and checks it and the channel.
   *
   * @throws IllegalArgumentException when the identifier is blank, holds
   *                                  whitespace, a colon or a slash, or the
   *                                  channel is blank
   */
  public Version {
    id = id.strip().toLowerCase(Locale.ROOT);
    if (id.isEmpty() || id.chars().anyMatch(character -> Character.isWhitespace(character)
        || Character.isSpaceChar(character)) || id.indexOf(':') >= 0 || id.indexOf('/') >= 0) {
      throw new IllegalArgumentException(String.format(
          "\"%s\" is not a version identifier: it is non-blank, unqualified, and holds no whitespace or slash.", id));
    }
    if (channel.isBlank()) {
      throw new IllegalArgumentException(String.format("Version %s needs the channel it was published on.", id));
    }
  }

  /**
   * Reads a catalog's versions from JSON: an array of objects, each with an
   * {@code id}, a {@code channel}, and optionally a {@code number} and the
   * moment it was {@code released}, such as
   * {@code {"id": "24w14a", "channel": "snapshot", "number": "1.20.5",
   * "released": "2024-04-03T11:49:39Z"}}.
   *
   * @param json the catalog's JSON, which this closes
   * @return the versions, in the order the JSON lists them
   * @throws IOException when the JSON cannot be read, is not such an array, or
   *                     holds a version that is not well formed
   */
  public static List<Version> read(@NonNull InputStream json) throws IOException {
    try (json) {
      JsonNode root = JsonMapper.builder().build().readTree(json);
      if (!root.isArray()) {
        throw new IOException("A catalog's JSON is an array of versions.");
      }
      List<Version> versions = new ArrayList<>();
      for (JsonNode entry : root) {
        versions.add(new Version(text(entry, "id"),
            Optional.ofNullable(entry.get("number")).map(JsonNode::asString).map(Number::parse),
            text(entry, "channel"),
            Optional.ofNullable(entry.get("released")).map(JsonNode::asString).map(Instant::parse)));
      }
      return List.copyOf(versions);
    } catch (JacksonException | IllegalArgumentException | DateTimeParseException exception) {
      throw new IOException(String.format("A catalog's JSON is malformed: %s", exception.getMessage()), exception);
    }
  }

  /**
   * Whether another version is this one, by identifier.
   *
   * @param other version to compare with
   * @return whether both have the same identifier
   */
  public boolean match(@NonNull Version other) {
    return id.equals(other.id);
  }

  /**
   * Reads one required text field of a catalog entry.
   */
  private static String text(JsonNode entry, String field) throws IOException {
    JsonNode value = entry.get(field);
    if (value == null || !value.isString()) {
      throw new IOException(String.format("A catalog's version needs \"%s\" as text: %s", field, entry));
    }
    return value.asString();
  }

  /**
   * A release number of any number of parts, compared part by part, an absent
   * part ordering first: {@code 26.3} comes before {@code 26.3.1}, and
   * {@code 1.21.80.3} has four parts.
   *
   * @param parts the number's parts, at least one, none negative
   */
  public record Number(@NonNull List<Integer> parts) implements Comparable<Number> {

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
     * Parses a release number exactly, such as {@code 1.20.5}.
     *
     * @param text the number's text
     * @return the number
     * @throws IllegalArgumentException when the text is not parts of digits
     *                                  joined by dots
     */
    public static Number parse(@NonNull String text) {
      if (!text.matches("\\d+(?:\\.\\d+)*")) {
        throw new IllegalArgumentException(String.format("%s is not a release number such as 1.20.5.", text));
      }
      return new Number(Arrays.stream(text.split("\\.")).map(Integer::parseInt).toList());
    }

    /**
     * Reads the dotted release number an identifier begins with, such as
     * {@code 1.21.4} in {@code 1.21.4-rc1}. A week snapshot such as
     * {@code 24w14a} begins with none; its catalog numbers it.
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
     * @return such as {@code 1.20.5}
     */
    @Override
    public String toString() {
      return parts.stream().map(String::valueOf).collect(Collectors.joining("."));
    }

    /**
     * Returns one part, an absent one ordering first.
     */
    private Integer part(int position) {
      return position < parts.size() ? parts.get(position) : -1;
    }
  }
}
