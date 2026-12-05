package cat.tabbie.sdk.distribution;

import java.util.Set;

import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.catalog.Release;
import cat.tabbie.sdk.target.Platform;
import cat.tabbie.sdk.target.Target;
import cat.tabbie.sdk.tree.Shape;
import lombok.NonNull;

/**
 * One file of an exact distribution release, such as a server's executable or a
 * loader's profile. Its distribution's
 * {@link cat.tabbie.sdk.moment.Install @Install} shape says where it goes.
 * Installing a component takes only its own content: it never downloads
 * runtimes, runs other installers, or starts processes. How a Cat running the
 * release starts, stops and holds its saving is its distribution's to say, and
 * carrying any of it out belongs to core.
 *
 * <p>
 * Implementations are records whose compact constructors copy their
 * collections and call {@link #validate(String, Set)}.
 */
public interface Component extends Release.Payload {

  /**
   * Stable component identity derived from the file coordinates, so equal
   * coordinates always yield the same identity across processes.
   *
   * @return component identity
   */
  default Identity<Component> componentId() {
    return Identity.create(coordinates().canonical());
  }

  /**
   * Human-readable canonical component name.
   *
   * @return component name
   */
  @NonNull
  String componentName();

  /**
   * Returns this component's primary content, as its provider declares
   * it.
   *
   * @return the content's file
   */
  @NonNull
  Shape.File source();

  /**
   * Returns the targets this component supports as a whole.
   *
   * @return immutable, nonempty supported targets
   */
  @NonNull
  Set<Target> targets();

  /**
   * Returns the machine platforms this component runs on, such as a native
   * server built for one operating system.
   *
   * @return immutable platforms, empty for every platform
   */
  @NonNull
  default Set<Platform> platforms() {
    return Set.of();
  }

  /**
   * Checks whether this component supports a target on a platform.
   *
   * @param target   selected target
   * @param platform target machine platform
   * @return whether one of its targets matches the target and the platform is
   *         accepted
   */
  default boolean supports(@NonNull Target target, @NonNull Platform platform) {
    return targets().stream().anyMatch(candidate -> candidate.match(target))
        && (platforms().isEmpty() || platforms().contains(platform));
  }

  /**
   * Checks declarations before a component is published.
   *
   * @param componentName candidate display name
   * @param targets       candidate targets
   * @throws IllegalArgumentException when the name is blank, there are no
   *                                  targets, or targets span distributions
   */
  static void validate(@NonNull String componentName, @NonNull Set<Target> targets) {
    if (componentName.isBlank() || targets.isEmpty()) {
      throw new IllegalArgumentException("A component needs a non-blank name and targets.");
    }
    if (targets.stream().map(Target::distribution).distinct().count() != 1) {
      throw new IllegalArgumentException("A component serves exactly one distribution.");
    }
  }
}
