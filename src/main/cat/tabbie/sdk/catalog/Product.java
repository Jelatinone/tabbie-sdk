package cat.tabbie.sdk.catalog;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.distribution.Component;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.registry.Registry;
import cat.tabbie.sdk.shape.Install;
import cat.tabbie.sdk.target.Environment;
import cat.tabbie.sdk.target.Target;
import lombok.NonNull;

/**
 * A provider-owned catalog project publishing releases of one distribution,
 * such as a server project's builds or a mod loader's. It mirrors
 * {@code Addon} for distributions. Implementations supply immutable, non-null
 * collections, a non-blank name, and builds released under this project's
 * coordinates for this project's distribution; {@link #validate} checks these.
 * Discovery may produce a project without builds.
 */
public interface Product {

  /**
   * Returns provider coordinates for this project.
   *
   * @return project coordinates
   */
  @NonNull
  Coordinate.Project coordinates();

  /**
   * Names this project for display.
   *
   * @return non-blank name
   */
  @NonNull
  String projectName();

  /**
   * Returns the distribution every release of this project runs as.
   *
   * @return the distribution's identifier
   */
  @NonNull
  Identity<Distribution> distribution();

  /**
   * Exposes the known releases of this project.
   *
   * @return immutable builds with distinct coordinates, possibly empty
   */
  @NonNull
  Set<Build> builds();

  /**
   * Exposes the most recent build of this project on any channel.
   *
   * @return latest build, or empty when no build is known
   */
  @NonNull
  default Optional<Build> latest() {
    return builds().stream()
        .max(Release.PUBLICATION_ORDER);
  }

  /**
   * Selects the most recent release on an accepted channel.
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
   * @param coordinates  candidate project coordinates
   * @param projectName  candidate display name
   * @param distribution candidate distribution
   * @param builds       candidate builds
   * @throws IllegalArgumentException when the name is blank, a build belongs to
   *                                  another project or serves another
   *                                  distribution, or build coordinates repeat
   */
  static void validate(
      @NonNull Coordinate.Project coordinates,
      @NonNull String projectName,
      @NonNull Identity<Distribution> distribution,
      @NonNull Set<Build> builds) {
    if (projectName.isBlank()) {
      throw new IllegalArgumentException("A product needs a non-blank name.");
    }
    if (!builds.stream().allMatch(build -> build.project().equals(coordinates))) {
      throw new IllegalArgumentException("Every build must be a release of this product's project.");
    }
    if (!builds.stream().allMatch(build -> build.distribution().equals(distribution))) {
      throw new IllegalArgumentException("Every build must serve this product's distribution.");
    }
    if (builds.stream().map(Build::coordinates).distinct().count() != builds.size()) {
      throw new IllegalArgumentException("Product builds must have distinct coordinates.");
    }
  }

  /**
   * A published release of one distribution: its components and every target
   * it serves, as its provider declares them. A release serves one
   * environment, so a client build and a server build of a distribution are
   * separate releases, on channels of their own. Where its content goes is
   * not the release's to say: its distribution's
   * {@link cat.tabbie.sdk.shape.Install @Install} shapes applying to its
   * targets say it, by version, and {@link #check(Registry)} checks one
   * does.
   *
   * @param coordinates   exact release coordinates
   * @param releaseName   non-blank display name
   * @param releaseDate   publication instant
   * @param releaseNumber positive provider-assigned release number
   * @param content       nonempty components, each a distinct file of this
   *                      release
   * @param distribution  distribution the release is for
   * @param targets       nonempty targets the release serves, such as every
   *                      game version it runs, all of one environment
   */
  record Build(
      @NonNull Coordinate.Build coordinates,
      @NonNull String releaseName,
      @NonNull Instant releaseDate,
      long releaseNumber,
      @NonNull Set<Component> content,
      @NonNull Identity<Distribution> distribution,
      @NonNull Set<Target> targets) implements Release<Component> {

    /**
     * Copies the components and targets, then checks shared
     * release invariants, that every component is a distinct file of this
     * release, that the targets are of its distribution and of one environment,
     * and that the components serve exactly the targets, and so only its
     * distribution.
     *
     * @throws IllegalArgumentException when publication invariants are
     *                                  violated, no target is given, a target
     *                                  is of another distribution or
     *                                  environment, a component serves a target
     *                                  that is not a target, or a target is
     *                                  served by no component
     */
    public Build {
      content = Set.copyOf(content);
      targets = Set.copyOf(targets);
      Release.validate(releaseName, releaseNumber);
      Release.Payload.validate(coordinates, content);
      if (targets.isEmpty()) {
        throw new IllegalArgumentException("A distribution release needs at least one target.");
      }
      if (targets.stream().anyMatch(candidate -> !candidate.distribution().equals(distribution))) {
        throw new IllegalArgumentException("Every target of a release must be of its distribution.");
      }
      if (targets.stream().map(Target::environment).distinct().count() != 1) {
        throw new IllegalArgumentException("Every target of a release must be of one environment; a client build and "
            + "a server build are separate releases.");
      }
      Set<Target> served = targets;
      Set<Component> components = content;
      if (components.stream()
          .flatMap(component -> component.targets().stream())
          .anyMatch(target -> served.stream().noneMatch(target::match))) {
        throw new IllegalArgumentException("Every target a component serves must be one of its release's.");
      }
      if (served.stream().anyMatch(candidate -> components.stream()
          .noneMatch(component -> component.targets().stream().anyMatch(candidate::match)))) {
        throw new IllegalArgumentException("Every target of a release must be served by one of its components.");
      }
    }

    /**
     * Returns the environment the release serves, which every target shares.
     *
     * @return environment of the targets
     */
    public Environment environment() {
      return targets.iterator().next().environment();
    }

    /**
     * Checks the release has somewhere to go: its distribution reaches, as
     * its {@link Install.Reach} says, the version of one of its targets in
     * its environment, through an {@code @Install} shape of its own or of a
     * distribution it extends.
     *
     * @param registry the registry
     * @return this release
     * @throws Violation with {@link Reason.Registry.Incomplete} when no such
     *                   shape takes what the release holds
     */
    public Build check(@NonNull Registry registry) {
      Optional<Type> served = registry.named(distribution, Distribution.class);
      boolean installed = served.isPresent() && registry.about(distribution, Install.Reaches.class)
          .filter(reach -> targets.stream()
              .anyMatch(target -> reach.appliesTo(served.get(), target.version(), target.environment())))
          .isPresent();
      if (!installed) {
        throw new Violation(new Reason.Registry.Incomplete(coordinates.canonical(),
            content.iterator().next().getClass().getName()));
      }
      return this;
    }
  }
}
