package cat.tabbie.sdk.target;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.moment.Change;
import cat.tabbie.sdk.moment.Hook;
import cat.tabbie.sdk.moment.Verb;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Registry;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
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
@Ruled(Applies.Check.class)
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
  @Ruled(Applies.Check.class)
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
     * Reads the regions a loaded type or method is under: its own
     * {@code @Applies} within those of each type it is written in, outwards.
     *
     * @param element the type or method, as loaded
     * @return the regions it applies to, {@link #EVERY} alone when none is
     *         declared
     */
    public static Set<Region> read(@NonNull AnnotatedElement element) {
      Class<?> declaring = element instanceof Method method ? method.getDeclaringClass() : (Class<?>) element;
      java.util.List<java.util.List<Applies>> levels = new ArrayList<>(Stream.<Class<?>>iterate(declaring,
          Objects::nonNull, Class::getEnclosingClass)
          .map(each -> java.util.List.of(each.getAnnotationsByType(Applies.class)))
          .toList()
          .reversed());
      if (element instanceof Method method) {
        levels.add(java.util.List.of(method.getAnnotationsByType(Applies.class)));
      }
      return of(levels);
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
   * The rules of {@code @Applies}: written only where something reads it, and
   * its bounds read in the line a {@code @Catalog} on the declaration or a type
   * around it names. When the registry loads, its distributions are known, read
   * that line, and bound versions it reads, in order.
   */
  final class Check implements Rule {

    /**
     * Makes the rule, as {@link Rule} does, once, by this constructor.
     */
    public Check() {
    }

    @Override
    public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
      return applies(declaration);
    }

    /**
     * Checks, for the type and each of its methods carrying {@code @Applies},
     * that every distribution it names is registered and reads the line its
     * bounds are read in, and that its bounds are versions of that line, in
     * order.
     */
    @Override
    public Stream<Reason> load(@NonNull Class<?> type, @NonNull Declaration declaration, @NonNull Registry registry) {
      String name = declaration.type().display();
      return Stream.concat(Stream.<AnnotatedElement>of(type), Stream.of(type.getDeclaredMethods())
          .filter(method -> method.getAnnotationsByType(Applies.class).length > 0))
          .flatMap(element -> load(element, element == type
              ? name
              : String.format("%s.%s", name, ((Method) element).getName()), registry));
    }

    /**
     * Checks one type's or method's {@code @Applies} against the registry.
     *
     * @param element  the type or method, as loaded
     * @param name     the declaration, as a refusal names it
     * @param registry the registry, read
     * @return every refusal, empty when it passes
     */
    private static Stream<Reason> load(AnnotatedElement element, String name, Registry registry) {
      Optional<String> unknown = Stream.of(element.getAnnotationsByType(Applies.class))
          .flatMap(applies -> Stream.of(applies.to()))
          .filter(distribution -> !distribution.equals(Applies.ANY)
              && !registry.distributions().containsKey(Identity.<Distribution>parse(distribution)))
          .findFirst();
      if (unknown.isPresent()) {
        return Stream.of(new Refusal.Unknown(name, unknown.get()));
      }
      Optional<Class<? extends Version<?>>> line = lineAround(element);
      if (line.isEmpty()) {
        return Stream.empty();
      }
      java.util.List<Reason> refusals = new ArrayList<>();
      for (Applies.Region region : Applies.Region.read(element)) {
        if (region.bounds().equals(Applies.Region.Bounds.EVERY)) {
          continue;
        }
        Set<String> strangers = region.distributions().stream()
            .filter(distribution -> !registry.line(Identity.parse(distribution)).equals(line))
            .collect(Collectors.toSet());
        if (!strangers.isEmpty()) {
          refusals.add(new Reason.Registry.Unaligned(name, line.get().getSimpleName(), strangers));
          continue;
        }
        ranged(name, line.get(), region.bounds()).ifPresent(refusals::add);
      }
      return refusals.stream();
    }

    /**
     * Checks a region's bounds are versions of its line, the first before the
     * second.
     *
     * @param name   the declaration, as a refusal names it
     * @param line   the line's version type
     * @param bounds the bounds, as written
     * @return the refusal, or empty when they pass
     */
    private static Optional<Reason> ranged(String name, Class<? extends Version<?>> line,
        Applies.Region.Bounds bounds) {
      Optional<Reason> fuzzy = Stream.of(Map.entry("since", bounds.since()), Map.entry("before", bounds.before()))
          .filter(entry -> entry.getValue().isPresent())
          .flatMap(entry -> fuzzy(name, line, entry.getValue().get(), entry.getKey()).stream())
          .findFirst();
      if (fuzzy.isPresent()) {
        return fuzzy;
      }
      if (bounds.since().isPresent() && bounds.before().isPresent() && Version.read(line, bounds.since().get())
          .order(Version.read(line, bounds.before().get())) >= 0) {
        return Optional.of(new Refusal.Hollow(name, bounds.since().get(), bounds.before().get()));
      }
      return Optional.empty();
    }

    /**
     * Checks a line reads one bound.
     *
     * @param name    the declaration, as a refusal names it
     * @param line    the line's version type
     * @param bound   the bound as written
     * @param element the element it is written in, {@code since} or
     *                {@code before}
     * @return the refusal, or empty when the line reads it
     */
    private static Optional<Reason> fuzzy(String name, Class<? extends Version<?>> line, String bound, String element) {
      try {
        Version.read(line, bound);
        return Optional.empty();
      } catch (IllegalArgumentException exception) {
        return Optional.of(new Refusal.Fuzzy(name, bound, element, line.getSimpleName(), exception.getMessage()));
      }
    }

    /**
     * Finds the nearest {@code @Catalog} on a loaded type or method, or a type
     * around it, which names the line its bounds are read in.
     *
     * @param element the type or method, as loaded
     * @return the line's version type, empty when none is named
     */
    private static Optional<Class<? extends Version<?>>> lineAround(AnnotatedElement element) {
      Class<?> declaring = element instanceof Method method ? method.getDeclaringClass() : (Class<?>) element;
      return Stream.<Class<?>>iterate(declaring, Objects::nonNull, Class::getEnclosingClass)
          .map(each -> each.getAnnotation(Catalog.class))
          .filter(Objects::nonNull)
          .<Class<? extends Version<?>>>map(Catalog::value)
          .findFirst();
    }

    /**
     * An {@code @Applies} only where something reads it: on a distribution,
     * whose own says the environments it runs in, on a type laying out or
     * wearing something within it, or on a moment; bounds read in the line a
     * {@code @Catalog} on the declaration or a type around it names; and a
     * {@code @Catalog} only on a distribution or around a bound.
     *
     * @param declaration the declaration
     * @return every refusal, empty when it passes
     */
    private static Stream<Reason.Declaration> applies(Declaration declaration) {
      Declaration.Type type = declaration.type();
      String name = type.display();
      Stream<Reason.Declaration> idle = type.applies().isEmpty() || type.is(Distribution.class)
          || new Layout(declaration).laid()
          ? Stream.empty()
          : Stream.of(new Reason.Declaration.Idle(name, "Applies", "nothing within it is a shape or an outfit"));
      Stream<Reason.Declaration> methods = type.methods().stream()
          .filter(method -> !method.applies().isEmpty())
          .filter(method -> method.marked(Verb.class).isEmpty() && method.marked(Hook.class).isEmpty()
              && !method.has(Change.After.class))
          .map(method -> new Reason.Declaration.Idle(String.format("%s.%s", name, method.name()), "Applies",
              "it is no moment, such as @Start"));
      Stream<Reason.Declaration> uncatalogued = cataloguedAround(type)
          ? Stream.empty()
          : Stream.concat(Stream.<Declaration.Element>of(type), type.methods().stream())
              .filter(element -> element.applies().stream().anyMatch(Check::bounded))
              .map(element -> new Refusal.Uncatalogued(element == type
                  ? name
                  : String.format("%s.%s", name, element.name())));
      return Stream.of(idle, methods, uncatalogued).flatMap(refusals -> refusals);
    }

    /**
     * Whether an {@code @Applies} bounds versions: names a {@code since} or a
     * {@code before} other than {@link Applies#ANY}.
     *
     * @param written the {@code @Applies} as written
     * @return true when it does
     */
    private static boolean bounded(Declaration.Values written) {
      return Stream.of("since", "before")
          .flatMap(key -> written.string(key).stream())
          .anyMatch(bound -> !bound.equals(Applies.ANY));
    }

    /**
     * Whether a type, one of its methods, or a type nested in it bounds
     * versions.
     *
     * @param type the type
     * @return true when something within it does
     */
    public static boolean boundedWithin(Declaration.Type type) {
      return Stream.concat(Stream.<Declaration.Element>of(type), type.methods().stream())
          .anyMatch(element -> element.applies().stream().anyMatch(Check::bounded))
          || type.nested().stream().anyMatch(Check::boundedWithin);
    }

    /**
     * Whether a type, or one it is nested in, carries {@code @Catalog}, naming
     * the line bounds within it are read in.
     *
     * @param type the type
     * @return true when one does
     */
    private static boolean cataloguedAround(Declaration.Type type) {
      return type.has(Catalog.class) || type.enclosing().filter(Check::cataloguedAround).isPresent();
    }
  }

  /**
   * Why a declaration breaks these rules.
   */
  sealed interface Refusal extends Reason.Declaration {

    /**
     * {@code @Applies(to)} naming a distribution no module registers, so it
     * would never apply. Only the registry, which sees every module, finds
     * it.
     *
     * @param declaration the declaration carrying {@code @Applies}
     * @param distribution the identifier it names
     */
    record Unknown(@NonNull String declaration, @NonNull String distribution) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s applies to %s, which no module registers. Name a registered distribution, or register one by that \
            identifier.""", declaration, distribution);
      }
    }

    /**
     * A bound in {@code @Applies} that the line it is read in can't read as
     * one of its versions.
     *
     * @param declaration the declaration carrying {@code @Applies}
     * @param bound       the bound as written
     * @param element     the element it is written in, {@code since} or
     *                    {@code before}
     * @param line        the version type reading it, by simple name
     * @param why         what the line says is wrong, as a sentence
     */
    record Fuzzy(
        @NonNull String declaration,
        @NonNull String bound,
        @NonNull String element,
        @NonNull String line,
        @NonNull String why) implements Refusal {

      @Override
      public String message() {
        return String.format("%s's @Applies(%s = \"%s\") isn't a version %s reads: %s", declaration, element, bound,
            line, why);
      }
    }

    /**
     * Bounds in {@code @Applies} whose {@code since} doesn't come before their
     * {@code before}, so the region applies to no version.
     *
     * @param declaration the declaration carrying {@code @Applies}
     * @param since       the first bound, as written
     * @param before      the second bound, as written
     */
    record Hollow(@NonNull String declaration, @NonNull String since, @NonNull String before)
        implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s's @Applies(since = "%s", before = "%s") applies to no version, since %s doesn't come before %s. \
            Swap them, or widen the range.""", declaration, since, before, since, before);
      }
    }

    /**
     * Bounds in {@code @Applies} with no {@code @Catalog} on the declaration
     * or around it naming the line they are read in.
     *
     * @param declaration the declaration carrying {@code @Applies}
     */
    record Uncatalogued(@NonNull String declaration) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s's @Applies bounds versions, but nothing names the line they're read in. Add @Catalog with the \
            line's version type to it, or to a type around it.""", declaration);
      }
    }
  }

}
