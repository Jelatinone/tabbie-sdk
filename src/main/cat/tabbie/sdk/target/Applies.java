package cat.tabbie.sdk.target;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.AnnotatedElement;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.catalog.Product;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Values;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.moment.Hook;
import cat.tabbie.sdk.moment.Verb;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.registry.Registry;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Layout;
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
@Ruled({Applies.SaysSomething.class, Applies.BoundsHaveCatalog.class, Applies.NamesRegisteredDistributions.class,
    Applies.DistributionsReadBoundsLine.class, Applies.BoundsAreVersions.class, Applies.RangeNotEmpty.class})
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
   * Holds the regions of a type or method naming several; written by the
   * compiler, not by hand.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target({ElementType.METHOD, ElementType.TYPE})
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
     * Returns the environments a distribution runs in: those of the nearest
     * type-level {@code @Applies} up what it extends that names any, or every
     * environment.
     *
     * @param registry the registry
     * @param id       the distribution's identifier
     * @return its environments, empty when none is registered by it
     * @throws Violation with {@link Reason.Registry.Duplicate} when two are
     *                   equally near
     */
    public static Set<Environment> environments(@NonNull Registry registry, @NonNull Identity<Distribution> id) {
      return Registered.Id.named(registry, id, Distribution.class)
          .map(type -> nearest(type).<Set<Environment>>map(declarer -> Stream.of(declarer
              .getDeclaredAnnotationsByType(Applies.class))
              .flatMap(applies -> Stream.of(applies.environments()))
              .collect(Collectors.toCollection(() -> EnumSet.noneOf(Environment.class))))
              .orElseGet(() -> EnumSet.allOf(Environment.class)))
          .map(Set::copyOf)
          .orElse(Set.of());
    }

    /**
     * Checks a release has somewhere to go: an
     * {@link cat.tabbie.sdk.moment.Install @Install} shape of its
     * distribution, or of a distribution it extends, applying to the
     * release's environment and to the version of one of its targets.
     *
     * @param registry the registry
     * @param build    release to check
     * @throws Violation with {@link Reason.Registry.Incomplete} when no such
     *                   shape takes what the release holds
     */
    public static void check(@NonNull Registry registry, @NonNull Product.Build build) {
      Set<String> names = Distribution.names(registry, build.distribution());
      boolean installed = registry.declarations().entrySet().stream()
          .filter(entry -> Layout.of(entry.getValue()).installed())
          .filter(entry -> Registered.Id.owner(registry, entry.getKey())
              .flatMap(owner -> Registered.Id.of(registry, owner))
              .filter(owner -> names.contains(owner.canonical()))
              .isPresent())
          .anyMatch(entry -> read(entry.getKey()).stream()
              .anyMatch(region -> region.appliesTo(names) && region.appliesTo(build.environment())
                  && build.targets().stream().anyMatch(candidate -> region.bounds().appliesTo(candidate.version()))));
      if (!installed) {
        throw new Violation(new Reason.Registry.Incomplete(build.coordinates().canonical(),
            build.content().iterator().next().getClass().getName()));
      }
    }

    /**
     * Finds the nearest type up what a distribution extends, itself first,
     * whose type-level {@code @Applies} names environments.
     *
     * @param type the distribution's type
     * @return the type, or empty when none does
     * @throws Violation with {@link Reason.Registry.Duplicate} when two are
     *                   equally near
     */
    private static Optional<Class<?>> nearest(Class<?> type) {
      for (java.util.List<Class<?>> level : Distribution.levels(type)) {
        java.util.List<Class<?>> holding = level.stream()
            .filter(declarer -> Stream.of(declarer.getDeclaredAnnotationsByType(Applies.class))
                .anyMatch(applies -> applies.environments().length > 0))
            .toList();
        if (holding.size() > 1) {
          throw new Violation(new Reason.Registry.Duplicate(String.format("%s, equally near %s",
              holding.stream().map(Class::getName).sorted().collect(Collectors.joining(" and ")), type.getName())));
        }
        if (holding.size() == 1) {
          return Optional.of(holding.getFirst());
        }
      }
      return Optional.empty();
    }

    /**
     * Reads the regions a loaded type or method is under: its own
     * {@code @Applies} within those of each type it is written in, outwards.
     *
     * @param element the type or method, as loaded
     * @return the regions it applies to, {@link #EVERY} alone when none is
     *         declared
     */
    public static Set<Region> read(@NonNull AnnotatedElement element) {
      Class<?> declaring = element instanceof java.lang.reflect.Method method
          ? method.getDeclaringClass()
          : (Class<?>) element;
      java.util.List<java.util.List<Applies>> levels = new ArrayList<>(Stream.<Class<?>>iterate(declaring,
          Objects::nonNull, Class::getEnclosingClass)
          .map(each -> java.util.List.of(each.getAnnotationsByType(Applies.class)))
          .toList()
          .reversed());
      if (element instanceof java.lang.reflect.Method method) {
        levels.add(java.util.List.of(method.getAnnotationsByType(Applies.class)));
      }
      return of(levels);
    }

    /**
     * Returns an element of a loaded type as loaded: the type itself, or its
     * method taking the same arguments.
     *
     * @param loaded  the type, as loaded
     * @param element the type, or one of its methods
     * @return the type or method, empty when it is neither
     */
    public static Optional<AnnotatedElement> declaring(@NonNull Class<?> loaded, @NonNull Element element) {
      if (element instanceof Type) {
        return Optional.of(loaded);
      }
      if (!(element instanceof Method method)) {
        return Optional.empty();
      }
      java.util.List<String> arguments = method.arguments().stream()
          .map(argument -> argument.qualified().replaceAll("<.*>", ""))
          .toList();
      return Stream.of(loaded.getDeclaredMethods())
          .filter(each -> each.getName().equals(method.name()) && Stream.of(each.getParameterTypes())
              .map(Class::getCanonicalName)
              .toList()
              .equals(arguments))
          .<AnnotatedElement>map(each -> each)
          .findFirst();
    }

    /**
     * Finds the line the bounds declared on a type or method are read in: the
     * nearest {@code @Catalog} on its type or one around it.
     *
     * @param element the type, or a method, as loaded
     * @return the line's version type, or empty when nothing around it names
     *         one
     */
    public static Optional<Class<? extends Version<?>>> lineAround(@NonNull AnnotatedElement element) {
      Class<?> declaring = element instanceof java.lang.reflect.Method method
          ? method.getDeclaringClass()
          : (Class<?>) element;
      return Stream.<Class<?>>iterate(declaring, Objects::nonNull, Class::getEnclosingClass)
          .map(each -> each.getAnnotation(Catalog.class))
          .filter(Objects::nonNull)
          .<Class<? extends Version<?>>>map(Catalog::value)
          .findFirst();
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
     *
     * @param written   the distributions the declaration names, empty for none
     * @param enclosing the distributions those enclosing it name
     * @return the distributions it applies to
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
   * {@code @Applies} says something where it sits: on a type, about a shape
   * within it, or about a registered type; on a method, about a moment.
   */
  record SaysSomething() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (element instanceof Type type) {
        return Applies.Region.written(type).isEmpty() || type.has(Registered.class) || Layout.of(type).laid()
            ? Optional.empty()
            : Optional.of(Reason.Declaration.redundant(SaysSomething.class, type.display(), "Applies",
                "nothing within it is a shape"));
      }
      return element instanceof Method method && !Applies.Region.written(method).isEmpty()
          && method.marked(Hook.class).isEmpty() && method.marked(Verb.class).isEmpty()
              ? Optional.of(Reason.Declaration.redundant(SaysSomething.class, method.display(), "Applies",
                  "it is no moment, such as @Start"))
              : Optional.empty();
    }
  }

  /**
   * An {@code @Applies} bounding versions has a line to read them in: a
   * {@code @Catalog} on its declaration or a type around it.
   */
  record BoundsHaveCatalog() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      Optional<Type> declaring = element instanceof Type type
          ? Optional.of(type)
          : element.parent().filter(Type.class::isInstance).map(Type.class::cast);
      return Applies.Region.written(element).stream().anyMatch(BoundsHaveCatalog::bounded)
          && declaring.filter(BoundsHaveCatalog::cataloguedAround).isEmpty()
              ? Optional.of(Reason.Declaration.of(BoundsHaveCatalog.class, element.display(),
                  "%s's @Applies bounds versions, but nothing names the line they're read in.")
                  .withFix(new Fix.Add("@Catalog", "with the line's version type to it, or to a type around it")))
              : Optional.empty();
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
   * Each distribution an {@code @Applies} names is one a module registers.
   *
   * @param loaded   the type, as loaded
   * @param registry the registry, read
   */
  record NamesRegisteredDistributions(@NonNull Class<?> loaded, @NonNull Registry registry)
      implements Rule.Runtime.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      Optional<AnnotatedElement> found = Region.declaring(loaded, element);
      if (found.isEmpty()) {
        return Optional.empty();
      }
      AnnotatedElement declaring = found.get();
      Optional<String> unknown = Stream.of(declaring.getAnnotationsByType(Applies.class))
          .flatMap(applies -> Stream.of(applies.to()))
          .filter(distribution -> !distribution.equals(ANY)
              && Registered.Id.named(registry, Identity.<Distribution>parse(distribution), Distribution.class)
                  .isEmpty())
          .findFirst();
      if (unknown.isPresent()) {
        return Optional.of(Reason.Declaration.of(NamesRegisteredDistributions.class, element.display(),
            "%s applies to %s, which no loaded module registers.", unknown.get())
            .withFix(new Fix.Help("Name a registered distribution, or register one by that identifier.")));
      }
      return Optional.empty();
    }
  }

  /**
   * An {@code @Applies} bounding versions names only distributions reading
   * the line its bounds are read in.
   *
   * @param loaded   the type, as loaded
   * @param registry the registry, read
   */
  @Require(NamesRegisteredDistributions.class)
  record DistributionsReadBoundsLine(@NonNull Class<?> loaded, @NonNull Registry registry)
      implements Rule.Runtime.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      Optional<AnnotatedElement> found = Region.declaring(loaded, element);
      if (found.isEmpty()) {
        return Optional.empty();
      }
      AnnotatedElement declaring = found.get();
      Optional<Class<? extends Version<?>>> line = Region.lineAround(declaring);
      for (Region region : line.isPresent() ? Region.read(declaring) : Set.<Region>of()) {
        Set<String> strangers = region.bounds().equals(Region.Bounds.EVERY)
            ? Set.of()
            : region.distributions().stream()
                .filter(distribution -> !Catalog.Line.line(registry, Identity.parse(distribution)).equals(line))
                .collect(Collectors.toSet());
        if (!strangers.isEmpty()) {
          return Optional.of(Reason.Declaration.of(DistributionsReadBoundsLine.class, element.display(),
              "%s bounds versions in %s, but %s read theirs in another line.", line.get().getSimpleName(),
              strangers.stream().sorted().collect(Collectors.joining(", ")))
              .withFix(new Fix.Help("Give each line its own declaration.")));
        }
      }
      return Optional.empty();
    }
  }

  /**
   * Each bound of an {@code @Applies} is a version its line reads.
   *
   * @param loaded   the type, as loaded
   * @param registry the registry, read
   */
  @Require(DistributionsReadBoundsLine.class)
  record BoundsAreVersions(@NonNull Class<?> loaded, @NonNull Registry registry)
      implements Rule.Runtime.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      Optional<AnnotatedElement> found = Region.declaring(loaded, element);
      if (found.isEmpty()) {
        return Optional.empty();
      }
      AnnotatedElement declaring = found.get();
      Optional<Class<? extends Version<?>>> line = Region.lineAround(declaring);
      for (Region region : line.isPresent() ? Region.read(declaring) : Set.<Region>of()) {
        for (Map.Entry<String, Optional<String>> bound : java.util.List.of(Map.entry("since",
            region.bounds().since()), Map.entry("before", region.bounds().before()))) {
          if (bound.getValue().isEmpty()) {
            continue;
          }
          try {
            Version.read(line.get(), bound.getValue().get());
          } catch (IllegalArgumentException exception) {
            return Optional.of(Reason.Declaration.of(BoundsAreVersions.class, element.display(),
                "%1$s's @Applies(%3$s = \"%2$s\") isn't a version %4$s reads: %5$s", bound.getValue().get(),
                bound.getKey(), line.get().getSimpleName(), exception.getMessage()));
          }
        }
      }
      return Optional.empty();
    }
  }

  /**
   * An {@code @Applies} bounding versions on both sides applies to some
   * version: its first comes before its last.
   *
   * @param loaded   the type, as loaded
   * @param registry the registry, read
   */
  @Require(BoundsAreVersions.class)
  record RangeNotEmpty(@NonNull Class<?> loaded, @NonNull Registry registry)
      implements Rule.Runtime.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      Optional<AnnotatedElement> found = Region.declaring(loaded, element);
      if (found.isEmpty()) {
        return Optional.empty();
      }
      AnnotatedElement declaring = found.get();
      Optional<Class<? extends Version<?>>> line = Region.lineAround(declaring);
      for (Region region : line.isPresent() ? Region.read(declaring) : Set.<Region>of()) {
        Optional<String> since = region.bounds().since();
        Optional<String> before = region.bounds().before();
        if (since.isPresent() && before.isPresent()
            && Version.read(line.get(), since.get()).order(Version.read(line.get(), before.get())) >= 0) {
          return Optional.of(Reason.Declaration.of(RangeNotEmpty.class, element.display(),
              """
                  %1$s's @Applies(since = "%2$s", before = "%3$s") applies to no version, since %2$s doesn't \
                  come before %3$s.""", since.get(), before.get())
              .withFix(new Fix.Help("Swap them, or widen the range.")));
        }
      }
      return Optional.empty();
    }
  }

}
