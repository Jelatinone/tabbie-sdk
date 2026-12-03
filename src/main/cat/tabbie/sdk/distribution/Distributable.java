package cat.tabbie.sdk.distribution;

import java.util.Set;

import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.catalog.Release;
import cat.tabbie.sdk.target.Platform;
import cat.tabbie.sdk.target.Target;
import cat.tabbie.sdk.tree.Shape;
import lombok.NonNull;

/**
 * One file of an exact distribution release, such as a server jar or a loader
 * profile. Its distribution's {@link cat.tabbie.sdk.moment.Install @Install}
 * shape says where it goes. Installing a distributable takes only its own
 * content: it never downloads runtimes, runs other installers, or starts
 * processes. How a Cat running the release
 * starts, stops and holds its saving is its distribution's
 * {@link cat.tabbie.sdk.meta.action.Start Start},
 * {@link cat.tabbie.sdk.meta.action.Stop Stop} and
 * {@link cat.tabbie.sdk.meta.action.Hold Hold} to say, and carrying any of it
 * out belongs to core.
 *
 * <p>
 * Implementations are records whose compact constructors copy their
 * collections and call {@link #validate(String, Set)}.
 */
public interface Distributable extends Release.Payload {

  /**
   * Stable distributable identity derived from the file coordinates, so equal
   * coordinates always yield the same identity across processes.
   *
   * @return distributable identity
   */
  default Identity<Distributable> distributableId() {
    return Identity.create(coordinates().canonical());
  }

  /**
   * Human-readable canonical distributable name.
   *
   * @return distributable name
   */
  @NonNull
  String distributableName();

  /**
   * Returns this distributable's primary content, as its provider declares
   * it.
   *
   * @return the content's file
   */
  @NonNull
  Shape.File source();

  /**
   * Returns the targets this distributable supports as a whole.
   *
   * @return immutable, nonempty supported targets
   */
  @NonNull
  Set<Target> targets();

  /**
   * Returns the machine platforms this distributable runs on, such as a native
   * server built for one operating system.
   *
   * @return immutable platforms, empty for every platform
   */
  @NonNull
  default Set<Platform> platforms() {
    return Set.of();
  }

  /**
   * Checks whether this distributable supports a target on a platform.
   *
   * @param target   selected target
   * @param platform target machine platform
   * @return whether one of its targets matches the target and the platform is accepted
   */
  default boolean supports(@NonNull Target target, @NonNull Platform platform) {
    return targets().stream().anyMatch(candidate -> candidate.match(target))
        && (platforms().isEmpty() || platforms().contains(platform));
  }

  /**
   * Checks declarations before a distributable is published.
   *
   * @param distributableName candidate display name
   * @param targets       candidate targets
   * @throws IllegalArgumentException when the name is blank, there are no
   *                                  targets, or targets span distributions
   */
  static void validate(@NonNull String distributableName, @NonNull Set<Target> targets) {
    if (distributableName.isBlank() || targets.isEmpty()) {
      throw new IllegalArgumentException("A distributable needs a non-blank name and targets.");
    }
    if (targets.stream().map(Target::distribution).distinct().count() != 1) {
      throw new IllegalArgumentException("A distributable serves exactly one distribution.");
    }
  }
}
