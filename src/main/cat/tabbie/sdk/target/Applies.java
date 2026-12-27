package cat.tabbie.sdk.target;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.catalog.Product;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Values;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.metatabbie.Patch;
import cat.tabbie.sdk.moment.At;
import cat.tabbie.sdk.moment.Moment;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.registry.Registry;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Added;
import cat.tabbie.sdk.shape.Install;
import cat.tabbie.sdk.shape.Perpatch;
import cat.tabbie.sdk.shape.Shaped;
import cat.tabbie.sdk.target.Platform.Architecture;
import cat.tabbie.sdk.target.Platform.Kernel;
import lombok.NonNull;

/**
 * The targets a declaration applies to: one region of distributions,
 * versions, environments and platforms, which a {@link Region} reads.
 * Repeated, it names several regions, and the declaration applies to each,
 * so one shape can apply to several distributions, each at versions of its
 * own, such as {@code @Applies(to = "acme:loader", since = "2.1")} beside
 * {@code @Applies(to = "acme:modded", since = "2.0")}.
 *
 * <p>
 * Placed on a type, it applies to every declaration within it, in nested
 * types too. Declarations nest element by element: what a nearer declaration
 * leaves out, it takes from the declaration enclosing it, so a family's
 * interface can say once which distributions its shapes serve, and each shape
 * only the versions it holds for. Each region of a nearer declaration takes
 * what it leaves out from each region enclosing it, and only narrows it: a
 * distribution it names outside those around it is refused. Where a type is
 * laid out narrows it first, as {@link Under} reads: written in a
 * distribution, it applies to that distribution, and as an addition, only
 * where what it adds to is. Outside every declaration, each element is every
 * value. An empty array or text leaves an element out, and {@link #ANY} names
 * every value explicitly, since an annotation cannot tell an element left out
 * from one written as its default. A distribution's own declaration says the
 * environments it runs in. One that nothing within it reads is refused.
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
@Target(ElementType.TYPE)
@Repeatable(Applies.List.class)
@Ruled({ Applies.SaysSomething.class, Applies.BoundsHaveCatalog.class, Applies.ReadsBounds.class,
    Applies.NamesRegisteredDistributions.class, Applies.DistributionsReadBoundsLine.class,
    Applies.BoundsAreVersions.class, Applies.RangeNotEmpty.class })
public @interface Applies {

  /**
   * Every value, written explicitly: as a bound, no bound; as the only
   * distribution, every distribution.
   */
  String ANY = "*";

  /**
   * Returns the distributions the region applies to, each by identifier, such
   * as {@code acme:vanilla}, or by the identifier of a type every one of them
   * extends, such as {@code acme:loader} for every mod loader. Identifiers are
   * text so that any module can name any distribution, including one another
   * module contributes.
   *
   * @return distribution identifiers, {@link #ANY} alone for every
   *         distribution, or empty to take the enclosing region's
   */
  String[] to() default {};

  /**
   * Returns the first version the region applies to, as its line writes it,
   * such as {@code 2.4.1}.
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
   * Holds the regions of a type naming several; written by the compiler, not
   * by hand.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.TYPE)
  @Ruled(Applies.class)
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
     * Reads the regions declared around a type or method, as written: its own
     * {@code @Applies} within those of each type it is written in, outwards.
     * Each region takes what it leaves out from each region enclosing it, and
     * a type declaring none keeps the enclosing regions as they are. Where it
     * applies, counting where it is laid out, is what {@link Under} says.
     *
     * @param element the type or method
     * @return the regions it applies to, {@link #EVERY} alone when none is
     *         declared
     * @throws IllegalArgumentException when a declaration is malformed
     */
    public static Set<Region> read(@NonNull Element element) {
      java.util.List<Element> levels = new ArrayList<>(element.around().reversed());
      if (!levels.contains(element)) {
        levels.add(element);
      }
      java.util.List<Region> regions = java.util.List.of(EVERY);
      for (Element level : levels) {
        java.util.List<Values> written = written(level);
        if (!written.isEmpty()) {
          regions = regions.stream()
              .flatMap(enclosing -> written.stream().map(each -> of(each, enclosing)))
              .toList();
        }
      }
      return Set.copyOf(regions);
    }

    /**
     * Reads one declaration within the region enclosing it: each element it
     * leaves out is the enclosing region's, and {@link Applies#ANY} is every
     * value.
     *
     * @param written   the declaration, as written
     * @param enclosing the region enclosing it
     * @return the region it applies to
     * @throws IllegalArgumentException when {@link Applies#ANY} is not alone
     *                                  among distributions, or the region is
     *                                  otherwise malformed
     */
    private static Region of(Values written, Region enclosing) {
      java.util.List<String> environments = written.strings("environments");
      java.util.List<Values> platforms = written.annotations("platforms");
      return new Region(distributions(written.strings("to"), enclosing.distributions),
          new Bounds(bound(written.string("since"), enclosing.bounds.since()),
              bound(written.string("before"), enclosing.bounds.before())),
          environments.isEmpty()
              ? enclosing.environments
              : environments.stream().map(Environment::valueOf).collect(Collectors.toSet()),
          platforms.isEmpty()
              ? enclosing.platforms
              : platforms.stream()
                  .map(platform -> new cat.tabbie.sdk.target.Platform(
                      Kernel.valueOf(platform.strings("kernel").getFirst()),
                      Architecture.valueOf(platform.strings("architecture").getFirst())))
                  .collect(Collectors.toSet()));
    }

    /**
     * Returns every {@code @Applies} written on an element, those repeated read
     * from the container the compiler writes them in.
     *
     * @param element the element
     * @return the declarations, in the order they are written, empty when it
     *         has none
     */
    public static java.util.List<Values> written(@NonNull Element element) {
      return Stream.concat(element.annotation(Applies.class).stream(), element.annotation(Applies.List.class).stream()
          .flatMap(list -> list.annotations("value").stream()))
          .toList();
    }

    /**
     * Checks a release has somewhere to go: an
     * {@link cat.tabbie.sdk.shape.Install @Install} shape of its
     * distribution, or of a distribution it extends, applying, as
     * {@link Under} reads it, to the release's environment and to the version
     * of one of its targets.
     *
     * @param registry the registry
     * @param build    release to check
     * @throws Violation with {@link Reason.Registry.Incomplete} when no such
     *                   shape takes what the release holds
     */
    public static void check(@NonNull Registry registry, @NonNull Product.Build build) {
      Set<String> names = registry.about(build.distribution(), Distribution.GoesBy.class)
          .map(Distribution.Names::names)
          .orElse(Set.of());
      Relation<Under> unders = registry.ordinance().facts(ReadsUnder.class);
      boolean installed = registry.ordinance().facts(Install.Installs.class).stream()
          .filter(each -> names.contains(each.owner().identity().canonical()))
          .flatMap(each -> unders.about(each.about()).stream())
          .flatMap(each -> each.regions().stream())
          .anyMatch(region -> region.appliesTo(names) && region.appliesTo(build.environment())
              && build.targets().stream().anyMatch(candidate -> region.bounds().appliesTo(candidate.version())));
      if (!installed) {
        throw new Violation(new Reason.Registry.Incomplete(build.coordinates().canonical(),
            build.content().iterator().next().getClass().getName()));
      }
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
     * Whether this region applies to every target another does: every
     * distribution, environment and platform it names, and every version
     * within its bounds. Bounds are compared as written, since reading them
     * takes their line: an open bound holds any, and a written one holds the
     * same one.
     *
     * @param other the other region
     * @param names every name the distribution an identifier names goes by,
     *              itself included
     * @return true when this one is at least as wide
     */
    public boolean contains(@NonNull Region other, @NonNull Function<String, Set<String>> names) {
      boolean distributed = distributions.isEmpty()
          || !other.distributions.isEmpty() && other.distributions.stream().allMatch(id -> appliesTo(names.apply(id)));
      boolean bounded = (bounds.since().isEmpty() || bounds.since().equals(other.bounds.since()))
          && (bounds.before().isEmpty() || bounds.before().equals(other.bounds.before()));
      return distributed && bounded
          && (environments.isEmpty() || !other.environments.isEmpty() && environments.containsAll(other.environments))
          && (platforms.isEmpty() || !other.platforms.isEmpty() && platforms.containsAll(other.platforms));
    }

    /**
     * Reads this region within one enclosing it, so a nearer declaration only
     * narrows: the distributions where one goes by the other's, the
     * environments and platforms both name, and each bound this region has,
     * else the enclosing region's.
     *
     * @param enclosing the region enclosing it
     * @param names     every name the distribution an identifier names goes
     *                  by, itself included
     * @return the targets both share, or empty when they share none
     */
    public Optional<Region> within(@NonNull Region enclosing, @NonNull Function<String, Set<String>> names) {
      Optional<Set<String>> distributed = shared(distributions, enclosing.distributions,
          (id, others) -> names.apply(id).stream().anyMatch(others::contains));
      Optional<Set<Environment>> environed = shared(environments, enclosing.environments,
          (each, others) -> others.contains(each));
      Optional<Set<cat.tabbie.sdk.target.Platform>> platformed = shared(platforms, enclosing.platforms,
          (each, others) -> others.contains(each));
      if (distributed.isEmpty() || environed.isEmpty() || platformed.isEmpty()) {
        return Optional.empty();
      }
      return Optional.of(new Region(distributed.get(),
          new Bounds(bounds.since().or(enclosing.bounds::since), bounds.before().or(enclosing.bounds::before)),
          environed.get(), platformed.get()));
    }

    /**
     * Gives the values two regions share of one element, where no value is
     * every value.
     *
     * @param <Value>   the kind of value
     * @param nearer    the nearer region's values
     * @param enclosing the enclosing region's values
     * @param within    whether a value of one lies within the other's values
     * @return the values both share, the other's when one is every value, or
     *         empty when they share none
     */
    private static <Value> Optional<Set<Value>> shared(
        Set<Value> nearer,
        Set<Value> enclosing,
        BiPredicate<Value, Set<Value>> within) {
      if (nearer.isEmpty() || enclosing.isEmpty()) {
        return Optional.of(nearer.isEmpty() ? enclosing : nearer);
      }
      Set<Value> shared = Stream.concat(
          nearer.stream().filter(each -> within.test(each, enclosing)),
          enclosing.stream().filter(each -> within.test(each, nearer)))
          .collect(Collectors.toSet());
      return Optional.of(shared).filter(each -> !each.isEmpty());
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
     *
     * @param named     the distributions the declaration names, empty for none
     * @param enclosing the distributions those enclosing it name
     * @return the distributions it applies to
     */
    private static Set<String> distributions(java.util.List<String> named, Set<String> enclosing) {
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
    private static Optional<String> bound(Optional<String> written, Optional<String> enclosing) {
      return written.isEmpty() ? enclosing : written.filter(bound -> !bound.equals(ANY));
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
       * @return such as {@code 2.1 up to 2.4}, {@code 2.1 onwards},
       *         {@code below 2.4} or {@code every version}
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

  /**
   * {@code @Applies} says something where it sits: about a registered type,
   * or about a shape, a moment or an {@link At} within it.
   */
  record SaysSomething() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && !Applies.Region.written(type).isEmpty()
          && !type.has(Registered.class) && !placed(type)
              ? Outcome.refused(Reason.Declaration.redundant(SaysSomething.class, type.display(), "Applies",
                  "nothing within it is a shape, a moment or an At"))
              : Outcome.holds();
    }

    /**
     * Whether a type says something of a place or a time: it is a shape,
     * installs files, or acts at a call, or a type within it does.
     *
     * @param type the type
     * @return true when it does
     */
    private static boolean placed(Type type) {
      return type.is(Shaped.Kind.class) || type.has(Shaped.class) || type.has(Install.class)
          || type.is(Moment.class) || type.is(At.class)
          || type.nested().stream().anyMatch(SaysSomething::placed);
    }
  }

  /**
   * An {@code @Applies} bounding versions has a line to read them in: a
   * {@code @Catalog} on its declaration or a type around it.
   */
  record BoundsHaveCatalog() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Type> declaring = element instanceof Type type
          ? Optional.of(type)
          : element.parent().filter(Type.class::isInstance).map(Type.class::cast);
      return Applies.Region.written(element).stream().anyMatch(BoundsHaveCatalog::bounded)
          && declaring.filter(BoundsHaveCatalog::cataloguedAround).isEmpty()
              ? Outcome.refused(Reason.Declaration.of(BoundsHaveCatalog.class, element.display(),
                  "%s's @Applies bounds versions, but nothing names the line they're read in.")
                  .withFix(new Fix.Add("@Catalog", "with the line's version type to it, or to a type around it")))
              : Outcome.holds();
    }

    /**
     * Whether an {@code @Applies} as written bounds versions.
     *
     * @param written its values
     * @return true when it names a bound other than {@link Applies#ANY}
     */
    private static boolean bounded(Values written) {
      return Stream.of("since", "before")
          .flatMap(key -> written.string(key).stream())
          .anyMatch(bound -> !bound.equals(ANY));
    }

    /**
     * Whether a type, or a type around it, carries {@code @Catalog}.
     *
     * @param type the type
     * @return true when one does
     */
    private static boolean cataloguedAround(Type type) {
      return type.has(Catalog.class) || type.outer().filter(BoundsHaveCatalog::cataloguedAround).isPresent();
    }
  }

  /**
   * The versions an {@code @Applies} bounds, and the line its bounds are read
   * in.
   *
   * @param about   the type or method it is written on
   * @param line    the line the nearest {@code @Catalog} around it names
   * @param regions the regions with bounds
   */
  record Bounded(@NonNull Element about, @NonNull Catalog.Line line, @NonNull Set<Region> regions)
      implements Fact {

    /**
     * Copies the regions.
     */
    public Bounded {
      regions = Set.copyOf(regions);
    }
  }

  /**
   * An {@code @Applies} reads as regions, whose bounds are read in the line
   * around it. One bounding nothing gives nothing.
   *
   * @param lines every line named
   */
  @Require({ SaysSomething.class, BoundsHaveCatalog.class })
  record ReadsBounds(@Require(Catalog.NamesOrderedVersion.class) @NonNull Relation<Catalog.Line> lines)
      implements Rule.Compile<Bounded> {

    @Override
    public Outcome<Bounded> process(@NonNull Element element) {
      Set<Region> bounded;
      try {
        bounded = Region.read(element).stream()
            .filter(region -> !region.bounds().equals(Region.Bounds.EVERY))
            .collect(Collectors.toSet());
      } catch (IllegalArgumentException exception) {
        return Outcome.refused(Reason.Declaration.of(ReadsBounds.class, element.display(),
            "%s's @Applies can't be read: %s", exception.getMessage()));
      }
      return element.around().stream()
          .flatMap(type -> lines.about(type).stream())
          .findFirst()
          .filter(line -> !bounded.isEmpty())
          .map(line -> Outcome.of(new Bounded(element, line, bounded)))
          .orElseGet(Outcome::holds);
    }
  }

  /**
   * Each distribution an {@code @Applies} names is one a module registers.
   *
   * @param named every registered type
   */
  @Require(ReadsBounds.class)
  record NamesRegisteredDistributions(
      @Require(Registered.NamesIdentifier.class) @NonNull Relation<Registered.Named> named)
      implements Rule.Runtime.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(Region.written(element).stream()
          .flatMap(applies -> applies.strings("to").stream())
          .filter(id -> !id.equals(ANY) && distribution(id, named).isEmpty())
          .findFirst()
          .map(id -> Reason.Declaration.of(NamesRegisteredDistributions.class, element.display(),
              "%s applies to %s, which no loaded module registers.", id)
              .withFix(new Fix.Help("Name a registered distribution, or register one by that identifier."))));
    }

    /**
     * Finds the distribution an {@code @Applies} names.
     *
     * @param id    the identifier, as written
     * @param named every registered type
     * @return the distribution, or empty when none is registered by it
     */
    public static Optional<Type> distribution(@NonNull String id, @NonNull Relation<Registered.Named> named) {
      Identity<?> identity = Identity.parse(id);
      return named.stream()
          .filter(each -> each.identity().equals(identity) && each.about().is(Distribution.class))
          .map(Registered.Named::about)
          .findFirst();
    }

    /**
     * Returns every name the distribution an {@code @Applies} names goes by.
     *
     * @param id    the identifier, as written
     * @param named every registered type
     * @param names every name each distribution goes by
     * @return its names and the identifier, or the identifier alone when no
     *         loaded module registers it
     */
    public static Set<String> goesBy(
        @NonNull String id,
        @NonNull Relation<Registered.Named> named,
        @NonNull Relation<Distribution.Names> names) {
      return Stream.concat(distribution(id, named).flatMap(names::about).stream()
          .flatMap(each -> each.names().stream()), Stream.of(id))
          .collect(Collectors.toSet());
    }
  }

  /**
   * An {@code @Applies} bounding versions names only distributions reading
   * the line its bounds are read in.
   *
   * @param bounded the bounds of each {@code @Applies}
   * @param named   every registered type
   * @param reads   the line each distribution reads
   */
  @Require({NamesRegisteredDistributions.class, ReadsBounds.class})
  record DistributionsReadBoundsLine(
      @Require(ReadsBounds.class) @NonNull Relation<Bounded> bounded,
      @Require(Registered.NamesIdentifier.class) @NonNull Relation<Registered.Named> named,
      @Require(Catalog.OneNearest.class) @NonNull Relation<Catalog.Reads> reads) implements Rule.Runtime.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Bounded> found = bounded.about(element);
      if (found.isEmpty()) {
        return Outcome.holds();
      }
      Type line = found.get().line().version();
      java.util.List<String> strangers = found.get().regions().stream()
          .flatMap(region -> region.distributions().stream())
          .filter(id -> NamesRegisteredDistributions.distribution(id, named)
              .flatMap(reads::about)
              .filter(read -> read.line().version().equals(line))
              .isEmpty())
          .distinct()
          .sorted()
          .toList();
      return strangers.isEmpty()
          ? Outcome.holds()
          : Outcome.refused(Reason.Declaration.of(DistributionsReadBoundsLine.class, element.display(),
              "%s bounds versions in %s, but %s read theirs in another line.", line.name(),
              String.join(", ", strangers))
              .withFix(new Fix.Help("Give each line its own declaration.")));
    }
  }

  /**
   * Each bound of an {@code @Applies} is a version its line reads.
   *
   * @param bounded the bounds of each {@code @Applies}
   */
  @Require({DistributionsReadBoundsLine.class, ReadsBounds.class})
  record BoundsAreVersions(@Require(ReadsBounds.class) @NonNull Relation<Bounded> bounded)
      implements Rule.Runtime.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(bounded.about(element).flatMap(each -> each.regions().stream()
          .map(Region::bounds)
          .flatMap(bounds -> Stream.concat(
              bounds.since().flatMap(since -> unread(each, "since", since)).stream(),
              bounds.before().flatMap(before -> unread(each, "before", before)).stream()))
          .findFirst()));
    }

    /**
     * Refuses a bound its line can't read.
     *
     * @param bounded the bounds it is one of
     * @param key     the element it is written in
     * @param bound   the bound
     * @return the refusal, or empty when the line reads it
     */
    private static Optional<Reason.Declaration> unread(Bounded bounded, String key, String bound) {
      try {
        Version.read(bounded.line().loaded(), bound);
        return Optional.empty();
      } catch (IllegalArgumentException exception) {
        return Optional.of(Reason.Declaration.of(BoundsAreVersions.class, bounded.about().display(),
            "%1$s's @Applies(%3$s = \"%2$s\") isn't a version %4$s reads: %5$s", bound, key,
            bounded.line().version().name(), exception.getMessage()));
      }
    }
  }

  /**
   * An {@code @Applies} bounding versions on both sides applies to some
   * version: its first comes before its last.
   *
   * @param bounded the bounds of each {@code @Applies}
   */
  @Require({BoundsAreVersions.class, ReadsBounds.class})
  record RangeNotEmpty(@Require(ReadsBounds.class) @NonNull Relation<Bounded> bounded) implements Rule.Runtime.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(bounded.about(element).flatMap(each -> each.regions().stream()
          .map(Region::bounds)
          .filter(bounds -> bounds.since().isPresent() && bounds.before().isPresent())
          .filter(bounds -> Version.read(each.line().loaded(), bounds.since().get())
              .order(Version.read(each.line().loaded(), bounds.before().get())) >= 0)
          .findFirst()
          .map(bounds -> Reason.Declaration.of(RangeNotEmpty.class, element.display(), """
              %1$s's @Applies(since = "%2$s", before = "%3$s") applies to no version, since %2$s doesn't come \
              before %3$s.""", bounds.since().get(), bounds.before().get())
              .withFix(new Fix.Help("Swap them, or widen the range.")))));
    }
  }

  /**
   * The environments a distribution runs in.
   *
   * @param about        the distribution
   * @param environments the environments
   */
  record Environments(@NonNull Type about, @NonNull Set<Environment> environments) implements Fact {

    /**
     * Copies the environments.
     */
    public Environments {
      environments = Set.copyOf(environments);
    }
  }

  /**
   * A distribution runs in the environments the nearest {@code @Applies} up
   * what it extends names, itself first, and in every one when none does. Two
   * equally near can't both say.
   */
  record OneNearestEnvironments() implements Rule.Compile<Environments> {

    @Override
    public Outcome<Environments> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      java.util.List<Type> near = Distribution.lineage(type).stream()
          .map(level -> level.stream().filter(each -> !named(each).isEmpty()).toList())
          .filter(level -> !level.isEmpty())
          .findFirst()
          .orElse(java.util.List.of());
      if (near.size() > 1) {
        return Outcome.refused(Reason.Declaration.tied(OneNearestEnvironments.class, type.display(), "Applies",
            near.stream().map(Type::display).toList()));
      }
      return Outcome.of(new Environments(type, near.isEmpty()
          ? Set.of(Environment.values())
          : named(near.getFirst())));
    }

    /**
     * Returns the environments a type's own {@code @Applies} names.
     *
     * @param type the type
     * @return the environments, empty when it names none
     */
    private static Set<Environment> named(Type type) {
      return Region.written(type).stream()
          .flatMap(written -> written.strings("environments").stream())
          .map(Environment::valueOf)
          .collect(Collectors.toSet());
    }
  }

  /**
   * Where a type applies: where it is laid out, narrowed by every
   * {@code @Applies} around it.
   *
   * @param about   the type
   * @param regions the regions it applies to, at least one
   */
  record Under(@NonNull Type about, @NonNull Set<Region> regions) implements Fact {

    /**
     * Copies the regions.
     */
    public Under {
      regions = Set.copyOf(regions);
    }
  }

  /**
   * A type applies only where it is laid out, and each {@code @Applies}
   * around it, outermost first, only narrows that. It is laid out in what it
   * adds to, wherever it is written, and otherwise in what it is written in:
   * <ul>
   * <li>a registered distribution is itself and every distribution extending
   * it;</li>
   * <li>a patch is where each shape holding it is, or where it is written
   * when none does;</li>
   * <li>an addition is where each type it adds to applies.</li>
   * </ul>
   * A declaration naming a distribution outside where the type already
   * applies is refused, and so is one sharing no environment or platform with
   * it. A patch's holders and a distribution's names may be another module's,
   * so this waits until every module is loaded.
   *
   * @param perpatches how each shape is one per patch
   * @param named      every registered type
   * @param names      every name each distribution goes by
   */
  record ReadsUnder(
      @Require(Perpatch.Finds.class) @NonNull Relation<Perpatch> perpatches,
      @Require(Registered.NamesIdentifier.class) @NonNull Relation<Registered.Named> named,
      @Require(Distribution.GoesBy.class) @NonNull Relation<Distribution.Names> names)
      implements Rule.Runtime<Under> {

    @Override
    public Outcome<Under> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      try {
        Set<Region> regions = laidOut(type, Set.of(type));
        if (regions.isEmpty()) {
          return Outcome.refused(Reason.Declaration.of(ReadsUnder.class, type.display(),
              "%s applies nowhere, since what it is laid out in applies nowhere."));
        }
        for (Type level : type.around().reversed()) {
          java.util.List<Values> written = Region.written(level);
          Set<Region> enclosing = regions;
          Optional<String> outside = written.stream()
              .flatMap(each -> each.strings("to").stream())
              .filter(id -> !id.equals(ANY) && enclosing.stream().noneMatch(region -> shares(id, region)))
              .findFirst();
          if (outside.isPresent()) {
            String applied = String.join(", ", enclosing.stream()
                .flatMap(region -> region.distributions().stream())
                .distinct()
                .sorted()
                .toList());
            return Outcome.refused(Reason.Declaration.of(ReadsUnder.class, type.display(),
                "%s applies only to %s, so the @Applies on %s can't name %s.", applied, level.display(), outside.get())
                .withFix(new Fix.Help("Name one of those, or one extending them, or lay it out in what it names.")));
          }
          regions = narrowed(written, regions);
          if (regions.isEmpty()) {
            return Outcome.refused(Reason.Declaration.of(ReadsUnder.class, type.display(), """
                %s applies nowhere, since the @Applies on %s shares no environment or platform with where it \
                already applies.""", level.display())
                .withFix(new Fix.Help("Name an environment or platform it already applies in.")));
          }
        }
        return Outcome.of(new Under(type, regions));
      } catch (IllegalArgumentException exception) {
        // A declaration that can't be read is refused where it is written, by ReadsBounds
        return Outcome.holds();
      }
    }

    /**
     * Returns where a type is laid out: in what it adds to, in itself when it
     * is a distribution or a patch something holds, and otherwise in what it
     * is written in.
     *
     * @param type the type
     * @param seen the types followed to reach it, itself included, so none is
     *             followed twice
     * @return the regions it is laid out in, {@link Region#EVERY} alone at the
     *         Cat's root
     */
    private Set<Region> laidOut(Type type, Set<Type> seen) {
      Optional<Added> added = Added.of(type);
      if (added.isPresent()) {
        return placed(added.get().to(), seen);
      }
      Optional<Registered.Named> distribution = named.about(type).filter(each -> type.is(Distribution.class));
      if (distribution.isPresent()) {
        return Set.of(new Region(Set.of(distribution.get().identity().canonical()), Region.Bounds.EVERY, Set.of(),
            Set.of()));
      }
      java.util.List<Type> holders = type.is(Patch.class)
          ? perpatches
              .filter(each -> each.how() == Perpatch.How.EACH && each.patch().is(type))
              .stream()
              .map(Perpatch::about)
              .toList()
          : java.util.List.of();
      if (!holders.isEmpty()) {
        return placed(holders, seen);
      }
      return type.outer().map(outer -> laidOut(outer, seen)).orElse(Set.of(Region.EVERY));
    }

    /**
     * Returns where each of some types applies, together, leaving out those
     * already followed.
     *
     * @param types the types
     * @param seen  the types followed so far
     * @return the regions any of them applies to, {@link Region#EVERY} alone
     *         when every one was followed already
     */
    private Set<Region> placed(java.util.List<Type> types, Set<Type> seen) {
      java.util.List<Type> followed = types.stream().filter(each -> !seen.contains(each)).toList();
      if (followed.isEmpty()) {
        return Set.of(Region.EVERY);
      }
      Set<Type> next = Stream.concat(seen.stream(), followed.stream()).collect(Collectors.toSet());
      return followed.stream()
          .flatMap(each -> applied(each, next).stream())
          .collect(Collectors.toSet());
    }

    /**
     * Returns where a type applies: where it is laid out, narrowed by every
     * {@code @Applies} around it, outermost first. Unlike
     * {@link #process(Element)}, it refuses nothing, since what it reads is
     * refused where it is processed.
     *
     * @param type the type
     * @param seen the types followed to reach it, itself included
     * @return the regions, empty when it applies nowhere
     */
    private Set<Region> applied(Type type, Set<Type> seen) {
      Set<Region> regions = laidOut(type, seen);
      for (Type level : type.around().reversed()) {
        regions = narrowed(Region.written(level), regions);
      }
      return regions;
    }

    /**
     * Narrows regions by the declarations on one type.
     *
     * @param written the declarations, empty for none
     * @param regions the regions they are within
     * @return the regions each declaration leaves within each region, the
     *         regions as they are when there are no declarations
     */
    private Set<Region> narrowed(java.util.List<Values> written, Set<Region> regions) {
      if (written.isEmpty()) {
        return regions;
      }
      return regions.stream()
          .flatMap(enclosing -> written.stream()
              .flatMap(each -> Region.of(each, enclosing).within(enclosing, this::goesBy).stream()))
          .collect(Collectors.toSet());
    }

    /**
     * Whether a distribution an {@code @Applies} names shares a target with a
     * region: whether it goes by one of the region's, or one of them goes by
     * it.
     *
     * @param id     the identifier, as written
     * @param region the region
     * @return true when it does, or when the region is every distribution
     */
    private boolean shares(String id, Region region) {
      return new Region(Set.of(id), Region.Bounds.EVERY, Set.of(), Set.of()).within(region, this::goesBy).isPresent();
    }

    /**
     * Returns every name the distribution an identifier names goes by.
     *
     * @param id the identifier
     * @return its names and the identifier
     */
    private Set<String> goesBy(String id) {
      return NamesRegisteredDistributions.goesBy(id, named, names);
    }
  }
}
