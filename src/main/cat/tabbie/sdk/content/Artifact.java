package cat.tabbie.sdk.content;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import cat.tabbie.sdk.catalog.Coordinate;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.catalog.Release;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.registry.Registry;
import cat.tabbie.sdk.shape.Install;
import cat.tabbie.sdk.target.Applies;
import cat.tabbie.sdk.target.Compatibility;
import cat.tabbie.sdk.target.Environment;
import cat.tabbie.sdk.target.Parity;
import cat.tabbie.sdk.target.Target;
import cat.tabbie.sdk.tree.Shape;
import cat.tabbie.sdk.rule.Relation;
import lombok.NonNull;

/**
 * Provider-described content of a family: a type of it a module registers.
 * Where a family's content goes is said by its shapes: an
 * {@link cat.tabbie.sdk.shape.Install @Install} shape nested in the family
 * takes each artifact's file, and the
 * {@link cat.tabbie.sdk.registry.Registry registry} reads them to say
 * where a family is supported. File coordinates identify the exact
 * provider-scoped payload; relations name catalog coordinates at any level,
 * matched by {@link Coordinate#includes(Coordinate)}.
 *
 * <p>
 * Every interface or class extending this one that a module
 * {@link cat.tabbie.sdk.registry.Registered registers} is a content family,
 * such as a game's add-ons or its data packs.
 */
public interface Artifact extends Release.Payload {

  /**
   * Whether a family's content installs on a distribution in an environment:
   * whether one of its {@link cat.tabbie.sdk.shape.Install @Install} shapes,
   * or the family itself, applies there, as
   * {@link Applies.Under} reads it: where it is laid
   * out, narrowed by the {@code @Applies} around it.
   *
   * @param registry     the registry
   * @param distribution the distribution's identifier
   * @param environment  the environment
   * @param family       the family, a type of it, or a family it is a type of
   * @return true when an install shape of the family applies there
   */
  static boolean supports(
      @NonNull Registry registry,
      @NonNull Identity<Distribution> distribution,
      @NonNull Environment environment,
      @NonNull Class<?> family) {
    Set<String> names = registry.about(distribution, Distribution.GoesBy.class)
        .map(Distribution.Names::names)
        .orElse(Set.of());
    Type kind = Type.of(family);
    Relation<Applies.Under> underneathAllRelations = registry.ordinance().facts(Applies.ReadsUnder.class);
    return registry.ordinance().facts(Install.Installs.class).stream()
        .filter(installed -> installed.owner().about().is(Artifact.class))
        .filter(installed -> kind.is(installed.owner().about()) || installed.owner().about().is(kind))
        .flatMap(installed -> underneathAllRelations.about(installed.about()).stream())
        .flatMap(under -> under.regions().stream())
        .anyMatch(region -> region.appliesTo(names) && region.appliesTo(environment));
  }

  /**
   * Assesses this artifact on a target: unsupported where its family installs
   * nowhere on the target's distribution and environment, and otherwise
   * supported where it names the target.
   *
   * @param registry the registry
   * @param target   the target
   * @return the assessment
   */
  default Compatibility compatibility(@NonNull Registry registry, @NonNull Target target) {
    if (!supports(registry, target.distribution(), target.environment(), getClass())) {
      return Compatibility.UNSUPPORTED;
    }
    return targets().stream().anyMatch(candidate -> candidate.match(target))
        ? Compatibility.SUPPORTED
        : Compatibility.UNKNOWN;
  }

  /**
   * Returns what every content family declares about an artifact, so a
   * family's own record holds only what is its alone.
   *
   * @apiNote The coordinates, name, source, targets, parity and relations
   *          below are read from these details.
   * @return checked artifact details
   */
  @NonNull
  Details details();

  /**
   * Returns the artifact's stable identity, derived from its file coordinates,
   * so equal coordinates give the same identity in every process.
   *
   * @return the artifact's identity
   */
  default Identity<Artifact> artifactId() {
    return Identity.create(coordinates().canonical());
  }

  @Override
  default Coordinate.File coordinates() {
    return details().coordinates();
  }

  /**
   * Returns the artifact's human-readable name.
   *
   * @return the artifact's name
   */
  @NonNull
  default String artifactName() {
    return details().artifactName();
  }

  /**
   * Returns this artifact's content, as its provider declares it.
   *
   * @return the content's file
   */
  @NonNull
  default Shape.File source() {
    return details().source();
  }

  /**
   * Returns the targets the whole artifact declares it supports.
   *
   * @return immutable, nonempty supported targets
   */
  @NonNull
  default Set<Target> targets() {
    return details().targets();
  }

  /**
   * Returns which multiplayer sides the artifact runs on, and what it requires
   * of the other side.
   *
   * @return side parity, {@link Parity#UNKNOWN} without evidence
   */
  @NonNull
  default Parity parity() {
    return details().parity();
  }

  /**
   * Returns the artifact's catalog relationships with other content, at most
   * one for each coordinate.
   *
   * @return immutable relations
   */
  @NonNull
  default Set<Relationship> relations() {
    return details().relations();
  }

  /**
   * Returns the catalog content that must be installed alongside the artifact.
   * A project coordinate is satisfied by any file of that project, a build
   * coordinate by any file of that release, and a file coordinate only by that
   * exact file.
   *
   * @return immutable required coordinates
   */
  default Set<Coordinate> depends() {
    return coordinates(Relationship.Required.class);
  }

  /**
   * Returns the catalog content that may not be installed alongside the
   * artifact, matched as {@link #depends()} matches.
   *
   * @return immutable conflicting coordinates
   */
  default Set<Coordinate> conflicts() {
    return coordinates(Relationship.Incompatible.class);
  }

  /**
   * Selects the coordinates of one kind of relation, such as
   * {@code Relation.Required.class}.
   *
   * @param kind the kind of relation
   * @return the coordinates, empty when it has none of that kind
   */
  private Set<Coordinate> coordinates(Class<? extends Relationship> kind) {
    return relations().stream()
        .filter(relation -> relation.getClass() == kind)
        .map(Relationship::coordinate)
        .collect(Collectors.toUnmodifiableSet());
  }

  /**
   * What every content family declares about an artifact, as its provider
   * describes it. Whether a declared target supports the artifact's family
   * depends on the shapes core has loaded, so it is not checked here: core
   * decides it while resolving, through
   * {@link #compatibility(Registry, Target)}.
   *
   * @param coordinates  exact provider file coordinates
   * @param artifactName non-blank display name
   * @param source       the content's file, as its provider declares it
   * @param targets      nonempty supported targets
   * @param parity       multiplayer side parity
   * @param relations    catalog relationships, one per coordinate
   */
  record Details(
      @NonNull Coordinate.File coordinates,
      @NonNull String artifactName,
      @NonNull Shape.File source,
      @NonNull Set<Target> targets,
      @NonNull Parity parity,
      @NonNull Set<Relationship> relations) {

    /**
     * Copies the sets and checks the declarations without reading content.
     *
     * @throws IllegalArgumentException when the name is blank, no target is
     *                                  declared, a relation includes this
     *                                  artifact, a coordinate has two
     *                                  relations, or an incompatibility
     *                                  includes another relation
     */
    public Details {
      targets = Set.copyOf(targets);
      relations = Set.copyOf(relations);
      if (artifactName.isBlank() || targets.isEmpty()) {
        throw new IllegalArgumentException("An artifact needs a non-blank name and supported targets.");
      }
      if (relations.stream().anyMatch(relation -> relation.coordinate().includes(coordinates))) {
        throw new IllegalArgumentException("Relations must not reference this artifact.");
      }
      if (relations.stream().map(Relationship::coordinate).distinct().count() != relations.size()) {
        throw new IllegalArgumentException("A coordinate may have only one relation.");
      }
      List<Coordinate> compatible = relations.stream()
          .filter(relation -> !(relation instanceof Relationship.Incompatible))
          .map(Relationship::coordinate)
          .toList();
      if (relations.stream()
          .filter(relation -> relation instanceof Relationship.Incompatible)
          .anyMatch(conflict -> compatible.stream().anyMatch(other -> conflict.coordinate().includes(other)))) {
        throw new IllegalArgumentException("An incompatibility must not include another relation.");
      }
    }
  }

  /**
   * A catalog relationship with other content, matched by
   * {@link Coordinate#includes(Coordinate)}. The set of relation kinds is
   * closed so that every kind has a defined meaning during resolution.
   */
  sealed interface Relationship
      permits Relationship.Required, Relationship.Optional, Relationship.Incompatible, Relationship.Embedded {

    /**
     * Returns the related catalog coordinate.
     *
     * @return related coordinate at any level
     */
    @NonNull
    Coordinate coordinate();

    /**
     * Content that must be installed alongside.
     *
     * @param coordinate required coordinate
     */
    record Required(@NonNull Coordinate coordinate) implements Relationship {
    }

    /**
     * Content that enhances this artifact when present.
     *
     * @param coordinate optional coordinate
     */
    record Optional(@NonNull Coordinate coordinate) implements Relationship {
    }

    /**
     * Content that may not be installed alongside.
     *
     * @param coordinate incompatible coordinate
     */
    record Incompatible(@NonNull Coordinate coordinate) implements Relationship {
    }

    /**
     * Content already bundled inside this artifact.
     *
     * @param coordinate embedded coordinate
     */
    record Embedded(@NonNull Coordinate coordinate) implements Relationship {
    }
  }
}
