package cat.tabbie.sdk.sample;

import cat.tabbie.sdk.target.Version;
import lombok.NonNull;

/**
 * The sample game's line: dotted release numbers, such as {@code 2.4.1},
 * ordered part by part.
 *
 * @param id the version's id
 */
public record AcmeVersion(@NonNull String id) implements Version<AcmeVersion> {

  /**
   * Checks the id is a release number.
   *
   * @throws IllegalArgumentException when it isn't
   */
  public AcmeVersion {
    Version.Number.parse(id);
  }

  @Override
  public int compareTo(@NonNull AcmeVersion other) {
    return Version.Number.parse(id).compareTo(Version.Number.parse(other.id));
  }
}
