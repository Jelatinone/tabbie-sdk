package cat.tabbie.sdk.target;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Identity;
import lombok.NonNull;

/**
 * The targets a declaration applies to: one region of distributions,
 * versions, environments and platforms, which a {@link Region} reads.
 * Repeated, it names several regions, and the declaration applies to each,
 * so one shape can apply to several distributions, each at versions of its
 * own, such as {@code @Applies(to = "minecraft-java:launcher", since = "1.14")}
 * beside {@code @Applies(to = "minecraft-java:forge", since = "1.13")}.
 *
 * <p>
 * Placed on a type, it applies to every declaration within it, in nested
 * types too. Declarations nest element by element: what a nearer declaration
 * leaves out, it takes from the declaration enclosing it, so a family's
 * interface can say once which distributions its shapes serve, and each shape
 * only the versions it holds for. Each region of a nearer declaration takes
 * what it leaves out from each region enclosing it. Outside every
 * declaration, each element is every value. An empty array or text leaves an
 * element out, and {@link #ANY} names every value explicitly, since an
 * annotation cannot tell an element left out from one written as its default.
 * A distribution's own declaration says the environments it runs in. One that
 * nothing within it reads is refused.
 *
 * <p>
 * Bounds are read in the line the nearest
 * {@link cat.tabbie.sdk.catalog.Catalog @Catalog} on the declaration or a type
 * around it names, never inferred from the distributions a region names. A
 * region with bounds names its distributions, and each reads that line. When
 * it loads, the registry refuses a bound the line can't read, bounds whose
 * {@code since} doesn't come before their {@code before}, and a distribution
 * reading another line.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
@Repeatable(Applies.List.class)
public @interface Applies {

  /**
   * Every value, written explicitly: as a bound, no bound; as the only
   * distribution, every distribution.
   */
  String ANY = "*";

  /**
   * Returns the distributions the region applies to, each by identifier, such
   * as {@code minecraft-bedrock:vanilla}, or by the identifier of a type every
   * one of them extends, such as {@code minecraft-java:launcher} for every Java
   * mod loader. Identifiers are text so
   * that any module can name any distribution, including one another module
   * contributes.
   *
   * @return distribution identifiers, {@link #ANY} alone for every
   *         distribution, or empty to take the enclosing region's
   */
  String[] to() default {};

  /**
   * Returns the first version the region applies to, as its line writes it,
   * such as {@code 1.20.5}.
   *
   * @return the version's id, {@link #ANY} for no lower bound, or empty to
   *         take the enclosing region's
   */
  String since() default "";

  /**
   * Returns the first version the region no longer applies to, so two regions
   * where one's {@code before} is the other's {@code since} meet without
   * sharing a version.
   *
   * @return the id of a version after {@link #since()}, {@link #ANY} for no
   *         upper bound, or empty to take the enclosing region's
   */
  String before() default "";

  /**
   * Returns the environments the region applies to, such as only dedicated
   * servers.
   *
   * @return environments, or empty to take the enclosing region's
   */
  Environment[] environments() default {};

  /**
   * Returns the platforms the region applies to, such as a native server
   * binary built for Linux on x64.
   *
   * @return platforms, or empty to take the enclosing region's
   */
  Platform[] platforms() default {};

  /**
   * One platform a region applies to: an operating system kernel together
   * with a processor architecture.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target({})
  @interface Platform {

    /**
     * Returns the platform's operating system kernel.
     *
     * @return kernel
     */
    cat.tabbie.sdk.target.Platform.Kernel kernel();

    /**
     * Returns the platform's processor architecture.
     *
     * @return architecture
     */
    cat.tabbie.sdk.target.Platform.Architecture architecture();
  }

  /**
   * Holds the regions of a type or method naming several; written by the
   * compiler, not by hand.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target({ElementType.METHOD, ElementType.TYPE})
  @interface List {

    /**
     * Returns the regions, in the order they are written.
     *
     * @return regions
     */
    Applies[] value();
  }

  /**
   * What one {@link Applies} declaration says, read within the region
   * enclosing it: the distributions, versions, environments and platforms a
   * declaration applies to. A region with bounds names its distributions,
   * since its bounds are compared with their versions; the registry checks
   * they read the line its bounds are read in when it loads.
   *
   * @param distributions identifiers of distributions and of types they
   *                      extend, empty for every distribution
   * @param bounds        versions, as their line writes them
   * @param environments  environments, empty for every environment
   * @param platforms     platforms, empty for every platform
   */
  record Region(
      @NonNull Set<String> distributions,
      @NonNull Bounds bounds,
      @NonNull Set<Environment> environments,
      @NonNull Set<cat.tabbie.sdk.target.Platform> platforms) {

    /**
     * Every target, as the region outside every declaration.
     */
    public static final Region EVERY = new Region(Set.of(), Bounds.EVERY, Set.of(), Set.of());

    /**
     * Copies the values, and checks the identifiers' form and that bounded
     * versions name their distributions.
     *
     * @throws IllegalArgumentException when an identifier is not a
     *                                  distribution identifier, or the
     *                                  versions are bounded while the region
     *                                  applies to every distribution
     */
    public Region {
      distributions = Set.copyOf(distributions);
      environments = Set.copyOf(environments);
      platforms = Set.copyOf(platforms);
      distributions.stream().sorted().forEach(Identity::parse);
      if (!bounds.equals(Bounds.EVERY) && distributions.isEmpty()) {
        throw new IllegalArgumentException(String.format("""
            A region applying to versions %s names its distributions, since its bounds are compared with their \
            versions.""", bounds));
      }
    }

    /**
     * Reads one declaration within the region enclosing it: each element it
     * leaves out is the enclosing region's, and {@link Applies#ANY} is every
     * value.
     *
     * @param written   declaration as written
     * @param enclosing region enclosing it, {@link #EVERY} for the outermost
     * @return the region it applies to
     * @throws IllegalArgumentException when {@link Applies#ANY} is not alone
     *                                  among distributions, or the region is
     *                                  otherwise malformed
     */
    public static Region of(@NonNull Applies written, @NonNull Region enclosing) {
      return new Region(distributions(written.to(), enclosing.distributions),
          new Bounds(bound(written.since(), enclosing.bounds.since()),
              bound(written.before(), enclosing.bounds.before())),
          written.environments().length == 0
              ? enclosing.environments
              : Set.copyOf(java.util.List.of(written.environments())),
          written.platforms().length == 0
              ? enclosing.platforms
              : Stream.of(written.platforms())
                  .map(platform -> new cat.tabbie.sdk.target.Platform(platform.kernel(), platform.architecture()))
                  .collect(Collectors.toSet()));
    }

    /**
     * Reads every declaration a type or method is under, as the processor and
     * the registry each find them: each level's within the regions of the
     * level enclosing it, so each of its regions takes what it leaves out from
     * each enclosing region. A level declaring none keeps the enclosing
     * regions as they are.
     *
     * @param declarations the declarations at each level, from the outermost
     *                     type to the declaration itself, each level's as
     *                     repeated
     * @return the regions it applies to, {@link #EVERY} alone when none
     *         declares any
     * @throws IllegalArgumentException when a declaration is malformed
     */
    public static Set<Region> of(@NonNull java.util.List<java.util.List<Applies>> declarations) {
      java.util.List<Region> regions = java.util.List.of(EVERY);
      for (java.util.List<Applies> level : declarations) {
        if (!level.isEmpty()) {
          regions = regions.stream()
              .flatMap(enclosing -> level.stream().map(written -> of(written, enclosing)))
              .toList();
        }
      }
      return Set.copyOf(regions);
    }

    /**
     * Whether this region applies to a distribution.
     *
     * @param names the distribution's identifier, and the identifiers of every
     *              registered type it extends
     * @return whether this applies to every distribution, or names one of them
     */
    public boolean appliesTo(@NonNull Set<String> names) {
      return distributions.isEmpty() || names.stream().anyMatch(distributions::contains);
    }

    /**
     * Whether this region applies to an environment.
     *
     * @param environment an environment
     * @return whether this applies to every environment, or names it
     */
    public boolean appliesTo(@NonNull Environment environment) {
      return environments.isEmpty() || environments.contains(environment);
    }

    /**
     * Whether this region applies to a platform.
     *
     * @param platform a platform
     * @return whether this applies to every platform, or names it
     */
    public boolean appliesTo(@NonNull cat.tabbie.sdk.target.Platform platform) {
      return platforms.isEmpty() || platforms.contains(platform);
    }

    /**
     * Reads the distributions a declaration names within those enclosing it.
     */
    private static Set<String> distributions(String[] written, Set<String> enclosing) {
      java.util.List<String> named = java.util.List.of(written);
      if (named.isEmpty()) {
        return enclosing;
      }
      if (named.contains(ANY)) {
        if (named.size() > 1) {
          throw new IllegalArgumentException(String.format(
              "Applies.ANY names every distribution, so it stands alone in to(), rather than beside %s.",
              String.join(", ", named.stream()
                  .filter(id -> !id.equals(ANY))
                  .toList())));
        }
        return Set.of();
      }
      return Set.copyOf(named);
    }

    /**
     * Reads a bound as written within the one enclosing it.
     *
     * @param written   the bound as written, empty when it is left out
     * @param enclosing the enclosing region's bound
     * @return the bound, empty for none
     */
    private static Optional<String> bound(String written, Optional<String> enclosing) {
      if (written.isEmpty()) {
        return enclosing;
      }
      return written.equals(ANY) ? Optional.empty() : Optional.of(written);
    }

    /**
     * The versions of one line from a first version up to, but not including,
     * a version where they end, so two regions where one ends where the other
     * begins meet without sharing a version. A bound left out is open. Bounds
     * are kept as written, and read in a version's own line when they are
     * compared with it.
     *
     * @param since  first version within, as its line writes it, or empty for
     *               no lower bound
     * @param before first version no longer within, as its line writes it, or
     *               empty for no upper bound
     */
    public record Bounds(@NonNull Optional<String> since, @NonNull Optional<String> before) {

      /**
       * Every version.
       */
      public static final Bounds EVERY = new Bounds(Optional.empty(), Optional.empty());

      /**
       * Whether a version lies within these bounds, each read in the version's
       * own line and compared in its order.
       *
       * @param version a version of the line the bounds are written in
       * @return whether it comes at or after {@code since} and before
       *         {@code before}
       * @throws IllegalArgumentException when the version's line can't read a
       *                                  bound, which the registry refuses
       *                                  when it loads
       */
      @SuppressWarnings("unchecked")
      public boolean appliesTo(@NonNull Version<?> version) {
        Class<? extends Version<?>> line = (Class<? extends Version<?>>) version.getClass();
        return since.map(bound -> Version.read(line, bound).order(version) <= 0).orElse(true)
            && before.map(bound -> version.order(Version.read(line, bound)) < 0).orElse(true);
      }

      /**
       * Describes the bounds as a message names them.
       *
       * @return such as {@code 1.14 up to 1.21}, {@code 1.14 onwards},
       *         {@code below 1.21} or {@code every version}
       */
      @Override
      public String toString() {
        if (since.isPresent() && before.isPresent()) {
          return String.format("%s up to %s", since.get(), before.get());
        }
        return since.map(bound -> String.format("%s onwards", bound))
            .or(() -> before.map(bound -> String.format("below %s", bound)))
            .orElse("every version");
      }
    }
  }
}
