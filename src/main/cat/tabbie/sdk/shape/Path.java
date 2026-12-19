package cat.tabbie.sdk.shape;

import java.util.List;
import java.util.Optional;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Rule;
import lombok.NonNull;

/**
 * The path a shape writes with {@link Shaped @Shaped}, from where it is
 * declared: a plain name for each part, which may hold placeholders, such as
 * {@code {name}} or a patch's. A shape writing none, such as a redefinition
 * staying where it was, has no path of its own.
 *
 * @param about the shape
 * @param parts its parts, at least one
 */
public record Path(@NonNull Type about, @NonNull List<String> parts) implements Fact {

  private static final Pattern PLACEHOLDER = Pattern.compile("\\{[^}/]+}");

  /**
   * Copies the parts.
   */
  public Path {
    parts = List.copyOf(parts);
  }

  /**
   * Reads the path a type writes.
   *
   * @param type the type
   * @return the path, or empty when it writes none
   */
  public static Optional<Path> of(@NonNull Type type) {
    return type.annotation(Shaped.class)
        .map(shaped -> shaped.strings("value"))
        .filter(parts -> !parts.isEmpty())
        .map(parts -> new Path(type, parts));
  }

  /**
   * Lists the placeholders in a part, or in a whole path as shown.
   *
   * @param text the text
   * @return the placeholders, in braces, in order, each as often as it is
   *         written
   */
  public static List<String> placeholders(@NonNull String text) {
    return PLACEHOLDER.matcher(text).results().map(MatchResult::group).toList();
  }

  /**
   * Finds the placeholder standing for a patch's name, which makes a shape one
   * per patch.
   *
   * @param text the text
   * @return the first placeholder but {@value Shaped#NAME}, or empty when it
   *         holds none
   */
  public static Optional<String> patch(@NonNull String text) {
    return placeholders(text).stream().filter(each -> !each.equals(Shaped.NAME)).findFirst();
  }

  /**
   * Shows it as a path.
   *
   * @return its parts joined by slashes
   */
  public String shown() {
    return String.join("/", parts);
  }

  /**
   * Gives the path each shape writes.
   */
  public record Finds() implements Rule.Compile<Path> {

    @Override
    public Outcome<Path> process(@NonNull Element element) {
      return element instanceof Type type
          ? Path.of(type).<Outcome<Path>>map(Outcome::of).orElseGet(Outcome::holds)
          : Outcome.holds();
    }
  }
}
