package cat.tabbie.sdk.catalog;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

import lombok.NonNull;

/**
 * A stable, typed reference to something, as the text that names it: a
 * registered type's identifier, such as the distribution
 * {@code minecraft-java:paper}, a provider's UUID, or an artifact's canonical
 * coordinates. The text comes back unchanged, so an identity can be persisted,
 * matched and shown as written; {@link #uuid()} gives the UUID it stands for
 * wherever one is wanted.
 *
 * @param <T>       the referenced domain type; this marker is checked at
 *                  compile time
 * @param canonical the text naming it, non-blank
 */
public record Identity<T>(@NonNull String canonical) {

  /**
   * One part of a registered identifier: lowercase letters and digits, in
   * hyphen-separated words.
   */
  public static final Pattern PART = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

  /**
   * Checks the text is not blank.
   *
   * @throws IllegalArgumentException when the text is blank
   */
  public Identity {
    if (canonical.isBlank()) {
      throw new IllegalArgumentException("An identity needs non-blank text naming what it refers to.");
    }
  }

  /**
   * Refers to something by an existing UUID, such as a provider's.
   *
   * @param <T> referenced domain type
   * @param id  existing UUID
   * @return typed identity, its text the UUID's
   */
  public static <T> Identity<T> create(@NonNull UUID id) {
    return new Identity<>(id.toString());
  }

  /**
   * Refers to something by complete canonical text, such as an artifact's
   * coordinates; callers supply their own namespace.
   *
   * @param <T>       referenced domain type
   * @param canonical complete canonical text
   * @return typed identity
   */
  public static <T> Identity<T> create(@NonNull String canonical) {
    return new Identity<>(canonical);
  }

  /**
   * Parses a registered type's identifier: a namespace and a name, each
   * lowercase letters and digits in hyphen-separated words, joined by a colon,
   * such as {@code minecraft-java:paper}. Identifiers are parsed once,
   * wherever text enters, so nothing past that reads them as text.
   *
   * @param <T>  referenced domain type
   * @param text the identifier's text
   * @return typed identity
   * @throws IllegalArgumentException when the text has no colon, more than
   *                                  one, or a part that is not lowercase
   *                                  letters and digits in hyphen-separated
   *                                  words
   */
  public static <T> Identity<T> parse(@NonNull String text) {
    int colon = text.indexOf(':');
    if (colon < 0 || text.indexOf(':', colon + 1) >= 0 || !PART.matcher(text.substring(0, colon)).matches()
        || !PART.matcher(text.substring(colon + 1)).matches()) {
      throw new IllegalArgumentException(String.format("%s is not an identifier, such as minecraft-java:paper.",
          text));
    }
    return new Identity<>(text);
  }

  /**
   * Returns the UUID this identity stands for: its text, when that is a UUID,
   * or a name UUID derived from its UTF-8 text. A derived one is an identity,
   * not a cryptographic content digest.
   *
   * @return the UUID
   */
  public UUID uuid() {
    try {
      UUID parsed = UUID.fromString(canonical);
      if (parsed.toString().equals(canonical)) {
        return parsed;
      }
    } catch (IllegalArgumentException exception) {
      // Not a UUID's text
    }
    return UUID.nameUUIDFromBytes(canonical.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Returns the text naming what this refers to.
   *
   * @return the canonical text
   */
  @Override
  public String toString() {
    return canonical;
  }
}
