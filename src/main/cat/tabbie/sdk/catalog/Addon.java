package cat.tabbie.sdk.catalog;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import cat.tabbie.sdk.content.Artifact;
import cat.tabbie.sdk.registry.Registry;
import cat.tabbie.sdk.target.Compatibility;
import cat.tabbie.sdk.target.Target;
import lombok.NonNull;

/**
 * A provider-owned catalog project with independently addressed builds.
 * Implementations supply immutable, non-null collections, a non-blank name,
 * builds released under this addon's project coordinates, and distinct build
 * coordinates; {@link #validate} checks these. Discovery may produce a project
 * with no builds; each published {@link Build} is complete.
 */
public interface Addon {

  /**
   * Returns provider coordinates for this project.
   *
   * @return project coordinates
   */
  @NonNull
  Coordinate.Project coordinates();

  /**
   * Identifies the owning catalog provider.
   *
   * @return provider identity using the same marker as
   *         {@link Provider#providerId()}
   */
  default Identity<Provider<?, ?>> providerId() {
    return coordinates().providerId();
  }

  /**
   * Identifies this project independently of its builds, derived from the
   * project coordinates.
   *
   * @return stable addon identity
   */
  default Identity<Addon> addonId() {
    return Identity.create(coordinates().canonical());
  }

  /**
   * Names this project for display.
   *
   * @return non-blank canonical name
   */
  @NonNull
  String addonName();

  /**
   * Exposes immutable build declarations owned by this addon.
   *
   * @return builds with distinct identities, possibly empty
   */
  @NonNull
  Set<Build> builds();

  /**
   * Exposes the most recent build owned by this addon on any channel.
   *
   * @return latest build, or empty when no build is known
   */
  @NonNull
  default Optional<Build> latest() {
    return builds().stream().max(Release.PUBLICATION_ORDER);
  }

  /**
   * Exposes the most recent build on an accepted channel, such as the latest
   * stable build for an update.
   *
   * @param channels accepted channels
   * @return latest accepted build, or empty when none is known
   */
  @NonNull
  default Optional<Build> latest(@NonNull Set<Coordinate.Channel> channels) {
    return builds().stream()
        .filter(build -> channels.contains(build.coordinates().channel()))
        .max(Release.PUBLICATION_ORDER);
  }

  /**
   * Checks copied constructor parameters before record fields are assigned.
   *
   * @param coordinates candidate project coordinates
   * @param addonName   candidate display name
   * @param builds      candidate builds
   * @throws IllegalArgumentException when the name is blank, a build belongs to
   *                                  another project, or build coordinates
   *                                  repeat
   */
  static void validate(
      @NonNull Coordinate.Project coordinates,
      @NonNull String addonName,
      @NonNull Set<Build> builds) {
    if (addonName.isBlank()) {
      throw new IllegalArgumentException("An addon needs a non-blank name.");
    }
    if (!builds.stream().allMatch(build -> build.project().equals(coordinates))) {
      throw new IllegalArgumentException("Every build must be a release of this addon's project.");
    }
    if (builds.stream().map(Build::coordinates).distinct().count() != builds.size()) {
      throw new IllegalArgumentException("Addon builds must have distinct coordinates.");
    }
  }

  /**
   * A published release of one fixed set of artifacts, installed together for
   * every advertised target. Every artifact explicitly supports every target
   * and may declare further targets of its own. External dependency
   * availability is resolved later.
   *
   * @param coordinates   exact release coordinates
   * @param releaseName   non-blank display name
   * @param releaseDate   publication instant
   * @param releaseNumber positive provider-assigned release number
   * @param targets       nonempty targets advertised for the entire build
   * @param content       nonempty artifacts, each a distinct file of this
   *                      release
   */
  record Build(
      @NonNull Coordinate.Build coordinates,
      @NonNull String releaseName,
      @NonNull Instant releaseDate,
      long releaseNumber,
      @NonNull Set<Target> targets,
      @NonNull Set<Artifact> content) implements Release<Artifact> {

    /**
     * Assesses this build on a target: unsupported where any of its artifacts
     * is, supported where every artifact is and the build names the target,
     * and otherwise unknown.
     *
     * @param registry the registry
     * @param target   the target
     * @return the assessment
     */
    public Compatibility compatibility(@NonNull Registry registry, @NonNull Target target) {
      Set<Compatibility> assessments = content.stream()
          .map(artifact -> artifact.compatibility(registry, target))
          .collect(Collectors.toSet());
      if (assessments.contains(Compatibility.UNSUPPORTED)) {
        return Compatibility.UNSUPPORTED;
      }
      return targets.stream().anyMatch(candidate -> candidate.match(target))
          && assessments.stream().allMatch(result -> result == Compatibility.SUPPORTED)
              ? Compatibility.SUPPORTED
              : Compatibility.UNKNOWN;
    }

    /**
     * Copies the targets and artifacts, then checks shared release invariants,
     * that every artifact is a distinct file of this release declaring every
     * target, and that no artifact conflicts with another of the same build.
     * Whether each target supports each artifact's family depends on the shapes
     * core has loaded, so {@link #compatibility(Registry, Target)}
     * assesses it.
     *
     * @throws IllegalArgumentException when publication invariants are
     *                                  violated, no target is advertised, an
     *                                  artifact does not declare every target,
     *                                  or artifacts conflict with each other
     */
    public Build {
      targets = Set.copyOf(targets);
      content = Set.copyOf(content);
      Release.validate(releaseName, releaseNumber);
      Release.Payload.validate(coordinates, content);
      if (targets.isEmpty()) {
        throw new IllegalArgumentException("A build needs at least one advertised target.");
      }
      Set<Target> advertised = targets;
      Set<Artifact> artifacts = content;
      if (artifacts.stream().anyMatch(artifact -> advertised.stream()
          .anyMatch(candidate -> artifact.targets().stream().noneMatch(candidate::match)))) {
        throw new IllegalArgumentException("Every build artifact must declare every advertised target.");
      }
      if (artifacts.stream().anyMatch(artifact -> artifact.conflicts().stream()
          .anyMatch(conflict -> artifacts.stream().anyMatch(other -> conflict.includes(other.coordinates()))))) {
        throw new IllegalArgumentException("Build artifacts must not conflict with each other.");
      }
    }

    /**
     * Creates a build of a single artifact installed for every target.
     *
     * @param coordinates   exact release coordinates
     * @param releaseName   non-blank display name
     * @param releaseDate   publication instant
     * @param releaseNumber positive provider-assigned release number
     * @param targets       nonempty targets advertised for the entire build
     * @param content       artifact supporting every target
     * @return build
     * @throws IllegalArgumentException when publication invariants are violated
     */
    public static Build of(
        @NonNull Coordinate.Build coordinates,
        @NonNull String releaseName,
        @NonNull Instant releaseDate,
        long releaseNumber,
        @NonNull Set<Target> targets,
        @NonNull Artifact content) {
      return new Build(coordinates, releaseName, releaseDate, releaseNumber,
          targets, Set.of(content));
    }
  }
}
