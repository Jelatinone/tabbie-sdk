package cat.tabbie.sdk.target;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Values;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Patch;
import cat.tabbie.sdk.moment.At;
import cat.tabbie.sdk.moment.Moment;
import cat.tabbie.sdk.registry.Registered;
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
 * The targets a declaration applies to: its distributions, versions,
 * environments and platforms, which the registry reads as a {@link Scope}
 * when it loads, each part a {@link Region}. Repeated, it names several
 * scopes, and the declaration applies to each, so one shape can apply to
 * several distributions, each at versions of its own, such as
 * {@code @Applies(to = "acme:loader", since = "2.1")} beside
 * {@code @Applies(to = "acme:modded", since = "2.0")}.
 *
 * <p>
 * Placed on a type, it applies to every declaration within it, in nested
 * types too. Where a type is laid out says first where it applies, as
 * {@link Under} reads: written in a distribution, it applies to that
 * distribution, and as an addition, only where what it adds to is. Each
 * declaration around it, outermost first, then only narrows that, in every
 * part alike: what it leaves out, it takes from the scope around it, and a
 * value it names outside that scope is refused. So a family's interface can
 * say once which distributions its shapes serve, and each shape only the
 * versions it holds for. Outside every declaration, each part is every value.
 * An empty array or text leaves a part out, and {@link #ANY} names every
 * value, which reads as leaving it out, since a declaration only narrows. A
 * distribution's own declaration says the environments it runs in. One that
 * nothing within it reads is refused.
 *
 * <p>
 * Bounds are read in the line the nearest
 * {@link cat.tabbie.sdk.catalog.Catalog @Catalog} on the declaration or a type
 * around it names, never inferred from the distributions it names. When it
 * loads, the registry refuses a distribution no module registers, a bound the
 * line can't read, and bounds whose {@code since} doesn't come before their
 * {@code before}; and where a type applies, it refuses bounds over every
 * distribution, or over one reading another line.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Repeatable(Applies.List.class)
@Ruled({ Applies.SaysSomething.class, Applies.Parses.class, Applies.BoundsHaveCatalog.class,
    Applies.ReadsUnder.class, Applies.DistributionsReadBoundsLine.class })
public @interface Applies {

  /**
   * Every value, written explicitly: as a bound, no bound; as the only
   * distribution, every distribution. A declaration only narrows the one
   * around it, so this reads as leaving the element out.
   */
  String ANY = "*";

  /**
   * Returns the distributions the declaration applies to, each by
   * identifier, such as {@code acme:vanilla}, or by the identifier of a type
   * every one of them extends, such as {@code acme:loader} for every mod
   * loader. Identifiers are text so that any module can name any
   * distribution, including one another module contributes.
   *
   * @return distribution identifiers, {@link #ANY} alone for every
   *         distribution, or empty to take the enclosing scope's
   */
  String[] to() default {};

  /**
   * Returns the first version the declaration applies to, as its line
   * writes it, such as {@code 2.4.1}.
   *
   * @return the version's id, {@link #ANY} for no lower bound, or empty to
   *         take the enclosing scope's
   */
  String since() default "";

  /**
   * Returns the first version the declaration no longer applies to, so two
   * declarations where one's {@code before} is the other's {@code since}
   * meet without sharing a version.
   *
   * @return the id of a version after {@link #since()}, {@link #ANY} for no
   *         upper bound, or empty to take the enclosing scope's
   */
  String before() default "";

  /**
   * Returns the environments the declaration applies to, such as only
   * dedicated servers.
   *
   * @return environments, or empty to take the enclosing scope's
   */
  Environment[] environments() default {};

  /**
   * Returns the platforms the declaration applies to, such as a native
   * server binary built for Linux on x64.
   *
   * @return platforms, or empty to take the enclosing scope's
   */
  Platform[] platforms() default {};

  /**
   * One platform a declaration applies to: an operating system kernel
   * together with a processor architecture.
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
   * Holds the declarations of a type naming several; written by the
   * compiler, not by hand.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.TYPE)
  @Ruled(Applies.class)
  @interface List {

    /**
     * Returns the declarations, in the order they are written.
     *
     * @return declarations
     */
    Applies[] value();
  }

  /**
   * One {@link Applies} as written, parsed once wherever it is read: the
   * distributions it names, by identity, the versions it bounds as their line
   * writes them, since only the registry reads them in a line, and its
   * environments and platforms. Each part it leaves out, or names with {@link Applies#ANY},
   * is every value.
   *
   * @param distributions identities of distributions and of types they
   *                      extend, empty for every distribution
   * @param versions      the versions it bounds, as written
   * @param environments  environments, empty for every environment
   * @param platforms     platforms, empty for every platform
   */
  record Written(
      @NonNull Set<Identity<Distribution>> distributions,
      @NonNull Versions versions,
      @NonNull Set<Environment> environments,
      @NonNull Set<cat.tabbie.sdk.target.Platform> platforms) {

    /**
     * Copies the values.
     */
    public Written {
      distributions = Set.copyOf(distributions);
      environments = Set.copyOf(environments);
      platforms = Set.copyOf(platforms);
    }

    /**
     * Parses every {@code @Applies} written on an element, those repeated
     * read from the container the compiler writes them in.
     *
     * @param element the element
     * @return the declarations, in the order they are written, empty when it
     *         has none
     * @throws IllegalArgumentException when {@link Applies#ANY} is not alone
     *                                  among a declaration's distributions,
     *                                  or one of them isn't an identifier
     */
    public static java.util.List<Written> of(@NonNull Element element) {
      return Stream.concat(element.annotation(Applies.class).stream(), element.annotation(Applies.List.class).stream()
          .flatMap(list -> list.annotations("value").stream()))
          .map(Written::of)
          .toList();
    }

    /**
     * Parses one {@code @Applies}.
     *
     * @param written its values
     * @return the declaration
     * @throws IllegalArgumentException when {@link Applies#ANY} is not alone
     *                                  among its distributions, or one of
     *                                  them isn't an identifier
     */
    private static Written of(Values written) {
      java.util.List<String> named = written.strings("to");
      if (named.contains(ANY) && named.size() > 1) {
        throw new IllegalArgumentException(String.format(
            "Applies.ANY names every distribution, so it stands alone in to(), rather than beside %s.",
            String.join(", ", named.stream()
                .filter(id -> !id.equals(ANY))
                .toList())));
      }
      return new Written(
          named.stream()
              .filter(id -> !id.equals(ANY))
              .map(id -> Identity.<Distribution>parse(id))
              .collect(Collectors.toSet()),
          Versions.of(written),
          written.strings("environments").stream()
              .map(Environment::valueOf)
              .collect(Collectors.toSet()),
          written.annotations("platforms").stream()
              .map(platform -> new cat.tabbie.sdk.target.Platform(
                  Kernel.valueOf(platform.strings("kernel").getFirst()),
                  Architecture.valueOf(platform.strings("architecture").getFirst())))
              .collect(Collectors.toSet()));
    }

    /**
     * Whether it bounds versions.
     *
     * @return true when it names a first version or one after
     */
    public boolean bounded() {
      return !(versions instanceof Versions.Unbounded);
    }

    /**
     * The versions a declaration applies to, as written: every one, those
     * from a first version on, those before a version where they end, or
     * those between the two, each version as its line writes it. Each kind
     * reads itself, in a line, into its {@link Bounded} kind, the versions
     * themselves.
     */
    public sealed interface Versions permits Versions.Unbounded, Versions.Since, Versions.Before, Versions.Between {

      /**
       * Reads the versions in a line.
       *
       * @param line the line the nearest {@code @Catalog} around the
       *             declaration names
       * @return the versions, bounded as written
       * @throws IllegalArgumentException when the line can't read a bound,
       *                                  or {@code since} doesn't come
       *                                  before {@code before}
       */
      @NonNull
      Bounded read(@NonNull Catalog.Line line);

      /**
       * Reads the versions an {@code @Applies} bounds, {@link Applies#ANY}
       * leaving a side open.
       *
       * @param written its values
       * @return the kind its {@code since} and {@code before} make
       */
      private static Versions of(Values written) {
        Optional<String> since = written.string("since").filter(bound -> !bound.equals(ANY));
        Optional<String> before = written.string("before").filter(bound -> !bound.equals(ANY));
        if (since.isPresent() && before.isPresent()) {
          return new Between(since.get(), before.get());
        }
        if (since.isPresent()) {
          return new Since(since.get());
        }
        if (before.isPresent()) {
          return new Before(before.get());
        }
        return new Unbounded();
      }

      /**
       * No bounds: every version.
       */
      record Unbounded() implements Versions {

        @Override
        public Bounded read(@NonNull Catalog.Line line) {
          return new Bounded.None();
        }
      }

      /**
       * Every version from a first one on.
       *
       * @param id the first version's id, as its line writes it
       */
      record Since(@NonNull String id) implements Versions {

        @Override
        public Bounded read(@NonNull Catalog.Line line) {
          return new Bounded.Lower(Version.read(line.loaded(), id));
        }
      }

      /**
       * Every version before one where they end.
       *
       * @param id the id of the first version no longer within, as its line
       *           writes it
       */
      record Before(@NonNull String id) implements Versions {

        @Override
        public Bounded read(@NonNull Catalog.Line line) {
          return new Bounded.Upper(Version.read(line.loaded(), id));
        }
      }

      /**
       * Every version from a first one up to one where they end.
       *
       * @param since  the first version's id
       * @param before the id of the first version no longer within
       */
      record Between(@NonNull String since, @NonNull String before) implements Versions {

        @Override
        public Bounded read(@NonNull Catalog.Line line) {
          return new Bounded.Both(Version.read(line.loaded(), since), Version.read(line.loaded(), before));
        }
      }
    }
  }

  /**
   * Where a declaration applies, as the registry reads it when it loads: its
   * distributions, versions, environments and platforms, each a
   * {@link Region} of its own. Read on its own, a part it leaves out is every
   * value; read within the scopes around it, it takes theirs.
   *
   * @param distributions registered distributions, each one extending a
   *                      distribution it names included, empty for every
   *                      distribution
   * @param versions      versions, read in the line its bounds are read in
   * @param environments  environments, empty for every environment
   * @param platforms     platforms, empty for every platform
   */
  record Scope(
      @NonNull Region.Distributions distributions,
      @NonNull Bounded versions,
      @NonNull Region.Environments environments,
      @NonNull Region.Platforms platforms) {

    /**
     * Every target, as the scope outside every declaration.
     */
    public static final Scope EVERY = new Scope(Region.Distributions.EVERY, new Bounded.None(),
        Region.Environments.EVERY, Region.Platforms.EVERY);

    /**
     * Gives every target of some distributions, as a type laid out in a
     * registered distribution applies to.
     *
     * @param distributions the distributions
     * @return every version, environment and platform of them
     */
    public static Scope of(@NonNull Region.Distributions distributions) {
      return new Scope(distributions, new Bounded.None(), Region.Environments.EVERY, Region.Platforms.EVERY);
    }

    /**
     * Reads a declaration bounding no versions as the registry knows it when
     * it loads: each distribution it names with every registered one
     * extending it, every version, and its environments and platforms as
     * written.
     *
     * @param written the declaration, as written
     * @param named   every registered type
     * @return the scope it says on its own, every value for each part it
     *         leaves out
     * @throws IllegalArgumentException when no registered distribution has an
     *                                  identity it names, or it bounds
     *                                  versions, which read in a line
     */
    public static Scope of(@NonNull Written written, @NonNull Relation<Registered.Named> named) {
      if (written.bounded()) {
        throw new IllegalArgumentException("A declaration bounding versions reads them in the line around it.");
      }
      return new Scope(Region.Distributions.of(written.distributions(), named), new Bounded.None(),
          new Region.Environments(written.environments()), new Region.Platforms(written.platforms()));
    }

    /**
     * Reads a declaration as the registry knows it when it loads, its bounds
     * as versions of the line around it: each distribution it names with
     * every registered one extending it, and its environments and platforms
     * as written.
     *
     * @param written the declaration, as written
     * @param named   every registered type
     * @param line    the line the nearest {@code @Catalog} around it names
     * @return the scope it says on its own, every value for each part it
     *         leaves out
     * @throws IllegalArgumentException when no registered distribution has an
     *                                  identity it names, the line can't read
     *                                  a bound, or {@code since} doesn't come
     *                                  before {@code before}
     */
    public static Scope of(
        @NonNull Written written,
        @NonNull Relation<Registered.Named> named,
        @NonNull Catalog.Line line) {
      return new Scope(Region.Distributions.of(written.distributions(), named), written.versions().read(line),
          new Region.Environments(written.environments()), new Region.Platforms(written.platforms()));
    }

    /**
     * Reads this scope within one enclosing it: each part within the
     * enclosing one.
     *
     * @param enclosing the scope enclosing it
     * @return the targets both share, or empty when a part shares none
     */
    public Optional<Scope> within(@NonNull Scope enclosing) {
      return distributions.within(enclosing.distributions)
          .flatMap(shared -> versions.within(enclosing.versions)
              .flatMap(bounded -> environments.within(enclosing.environments)
                  .flatMap(environed -> platforms.within(enclosing.platforms)
                      .map(platformed -> new Scope(shared, bounded, environed, platformed)))));
    }

    /**
     * Whether this scope has every target another has, each part at least as
     * wide as the other's.
     *
     * @param other the other scope
     * @return true when it is at least as wide
     */
    public boolean contains(@NonNull Scope other) {
      return distributions.contains(other.distributions) && versions.contains(other.versions)
          && environments.contains(other.environments) && platforms.contains(other.platforms);
    }

    /**
     * Whether this scope applies to a distribution, at a version, in an
     * environment.
     *
     * @param distribution the registered distribution
     * @param version      a version of the line it reads
     * @param environment  the environment
     * @return true when every part has it
     */
    public boolean appliesTo(
        @NonNull Type distribution,
        @NonNull Version<?> version,
        @NonNull Environment environment) {
      return distributions.appliesTo(distribution) && environments.appliesTo(environment)
          && versions.appliesTo(version);
    }
  }

  /**
   * {@code @Applies} says something where it sits: about a registered type,
   * or about a shape, a moment or an {@link At} within it.
   */
  record SaysSomething() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && (type.has(Applies.class) || type.has(Applies.List.class))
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
      return type.is(Shaped.Place.class) || type.has(Shaped.class) || type.has(Install.class)
          || type.is(Moment.class) || type.is(At.class)
          || type.nested().stream().anyMatch(SaysSomething::placed);
    }
  }

  /**
   * An {@code @Applies} parses: {@link Applies#ANY} stands alone among its
   * distributions, and each other one is an identifier.
   */
  @Require(SaysSomething.class)
  record Parses() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      try {
        Written.of(element);
        return Outcome.holds();
      } catch (IllegalArgumentException exception) {
        return Outcome.refused(Reason.Declaration.of(Parses.class, element.display(),
            "%s's @Applies can't be read: %s", exception.getMessage()));
      }
    }
  }

  /**
   * An {@code @Applies} bounding versions has a line to read them in: a
   * {@code @Catalog} on its declaration or a type around it.
   */
  @Require(Parses.class)
  record BoundsHaveCatalog() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Type> declaring = element instanceof Type type
          ? Optional.of(type)
          : element.parent().filter(Type.class::isInstance).map(Type.class::cast);
      return Written.of(element).stream().anyMatch(Written::bounded)
          && declaring.filter(BoundsHaveCatalog::cataloguedAround).isEmpty()
              ? Outcome.refused(Reason.Declaration.of(BoundsHaveCatalog.class, element.display(),
                  "%s's @Applies bounds versions, but nothing names the line they're read in.")
                  .withFix(new Fix.Add("@Catalog", "with the line's version type to it, or to a type around it")))
              : Outcome.holds();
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
      java.util.List<Type> near;
      try {
        near = Distribution.lineage(type).stream()
            .map(level -> level.stream().filter(each -> !named(each).isEmpty()).toList())
            .filter(level -> !level.isEmpty())
            .findFirst()
            .orElse(java.util.List.of());
      } catch (IllegalArgumentException exception) {
        // Parses refuses a declaration that can't be parsed, where it is written
        return Outcome.holds();
      }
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
     * @throws IllegalArgumentException when a declaration can't be parsed
     */
    private static Set<Environment> named(Type type) {
      return Written.of(type).stream()
          .flatMap(written -> written.environments().stream())
          .collect(Collectors.toSet());
    }
  }

  /**
   * Where a type applies: where it is laid out, narrowed by every
   * {@code @Applies} around it.
   *
   * @param about  the type
   * @param scopes the scopes it applies to, at least one
   */
  record Under(@NonNull Type about, @NonNull Set<Scope> scopes) implements Fact {

    /**
     * Copies the scopes.
     */
    public Under {
      scopes = Set.copyOf(scopes);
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
   * Each declaration is read here, into a {@link Scope}: a distribution it
   * names that no module registers is refused, and so is a bound its line
   * can't read, or a {@code since} that doesn't come before its
   * {@code before}. A declaration naming a value outside where the type
   * already applies is refused, in any part, and so is one sharing nothing
   * with it. What a declaration says wrong of itself is refused where it is
   * written; what where a type is laid out makes wrong is refused at the
   * type. A patch's holders and a distribution's extensions may be another
   * module's, so this waits until every module is loaded.
   *
   * @param perpatches how each shape is one per patch
   * @param named      every registered type
   * @param lines      every line named
   */
  record ReadsUnder(
      @Require(Perpatch.Finds.class) @NonNull Relation<Perpatch> perpatches,
      @Require(Registered.NamesIdentifier.class) @NonNull Relation<Registered.Named> named,
      @Require(Catalog.NamesOrderedVersion.class) @NonNull Relation<Catalog.Line> lines)
      implements Rule.Runtime<Under> {

    @Override
    public Outcome<Under> process(@NonNull Element element) {
      return element instanceof Type type ? under(type) : Outcome.holds();
    }

    /**
     * Reads where a type applies: where it is laid out, narrowed by each
     * declaration around it, outermost first.
     *
     * @param type the type
     * @return where it applies, refused when it applies nowhere, when one of
     *         its own declarations can't be read, or when a declaration
     *         around it can't narrow where it already applies; a declaration
     *         around it wrong there too is refused where it is written
     */
    private Outcome<Under> under(Type type) {
      Set<Scope> scopes = laidOut(type, Set.of(type));
      if (scopes.isEmpty()) {
        return Outcome.refused(Reason.Declaration.of(ReadsUnder.class, type.display(),
            "%s applies nowhere, since what it is laid out in applies nowhere."));
      }
      for (Type level : type.around().reversed()) {
        Optional<java.util.List<Scope>> said = said(level);
        if (said.isEmpty()) {
          return level.equals(type)
              ? unread(level).<Outcome<Under>>map(Outcome::refused).orElseGet(Outcome::holds)
              : Outcome.holds();
        }
        if (said.get().isEmpty()) {
          continue;
        }
        Set<Scope> enclosing = scopes;
        Set<Scope> narrowed = narrowed(said.get(), enclosing);
        Optional<Reason.Declaration> wrong = said.get().stream()
            .flatMap(nearer -> outside(type, level, nearer, enclosing).stream())
            .findFirst()
            .or(() -> narrowed.isEmpty() ? Optional.of(nowhere(type, level)) : Optional.empty());
        if (wrong.isPresent()) {
          // Where the type around it is laid out the same, it is refused there
          return level.equals(type) || !(under(level) instanceof Outcome.Refuses<Under>)
              ? Outcome.refused(wrong.get())
              : Outcome.holds();
        }
        scopes = narrowed;
      }
      return Outcome.of(new Under(type, scopes));
    }

    /**
     * Returns where a type is laid out: in what it adds to, in itself when it
     * is a distribution or a patch something holds, and otherwise in what it
     * is written in.
     *
     * @param type the type
     * @param seen the types followed to reach it, itself included, so none is
     *             followed twice
     * @return the scopes it is laid out in, {@link Scope#EVERY} alone at the
     *         Cat's root
     */
    private Set<Scope> laidOut(Type type, Set<Type> seen) {
      Optional<Added> added = Added.of(type);
      if (added.isPresent()) {
        return placed(added.get().to(), seen);
      }
      if (type.is(Distribution.class) && named.about(type).isPresent()) {
        return Set.of(Scope.of(Region.Distributions.extending(java.util.List.of(type), named)));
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
      return type.outer().map(outer -> laidOut(outer, seen)).orElse(Set.of(Scope.EVERY));
    }

    /**
     * Returns where each of some types applies, together, leaving out those
     * already followed.
     *
     * @param types the types
     * @param seen  the types followed so far
     * @return the scopes any of them applies to, {@link Scope#EVERY} alone
     *         when every one was followed already
     */
    private Set<Scope> placed(java.util.List<Type> types, Set<Type> seen) {
      java.util.List<Type> followed = types.stream().filter(each -> !seen.contains(each)).toList();
      if (followed.isEmpty()) {
        return Set.of(Scope.EVERY);
      }
      Set<Type> next = Stream.concat(seen.stream(), followed.stream()).collect(Collectors.toSet());
      return followed.stream()
          .flatMap(each -> applied(each, next).stream())
          .collect(Collectors.toSet());
    }

    /**
     * Returns where a type applies: where it is laid out, narrowed by every
     * {@code @Applies} around it, outermost first. Unlike
     * {@link #under(Type)}, it refuses nothing, since what it reads is
     * refused where it is processed.
     *
     * @param type the type
     * @param seen the types followed to reach it, itself included
     * @return the scopes, empty when it applies nowhere
     */
    private Set<Scope> applied(Type type, Set<Type> seen) {
      Set<Scope> scopes = laidOut(type, seen);
      for (Type level : type.around().reversed()) {
        Optional<java.util.List<Scope>> said = said(level);
        if (said.isEmpty()) {
          return Set.of();
        }
        if (!said.get().isEmpty()) {
          scopes = narrowed(said.get(), scopes);
        }
      }
      return scopes;
    }

    /**
     * Narrows scopes by the scopes the declarations on one type say.
     *
     * @param said      what each declaration says, read on its own
     * @param enclosing the scopes they are within
     * @return what each declaration leaves within each scope, empty when
     *         nothing is left
     */
    private static Set<Scope> narrowed(java.util.List<Scope> said, Set<Scope> enclosing) {
      return enclosing.stream()
          .flatMap(around -> said.stream().flatMap(nearer -> nearer.within(around).stream()))
          .collect(Collectors.toSet());
    }

    /**
     * Reads what the declarations on a type say, each on its own.
     *
     * @param level the type
     * @return a scope for each declaration, none when it has none, or empty
     *         when one can't be read, which is refused where it is written
     */
    private Optional<java.util.List<Scope>> said(Type level) {
      java.util.List<Written> written;
      try {
        written = Written.of(level);
      } catch (IllegalArgumentException exception) {
        // Parses refuses a declaration that can't be parsed, where it is written
        return Optional.empty();
      }
      Optional<Catalog.Line> line = lines.about(level);
      return written.stream().allMatch(each -> (!each.bounded() || line.isPresent())
          && unread(each, level, line).isEmpty())
              ? Optional.of(written.stream()
                  .map(each -> line.map(around -> Scope.of(each, named, around)).orElseGet(() -> Scope.of(each, named)))
                  .toList())
              : Optional.empty();
    }

    /**
     * Gives why a type's own declarations can't be read, as this rule refuses
     * them.
     *
     * @param level the type
     * @return the first refusal, or empty when another rule refuses them: a
     *         declaration that can't be parsed, or bounds with no line to
     *         read them in
     */
    private Optional<Reason.Declaration> unread(Type level) {
      Optional<Catalog.Line> line = lines.about(level);
      try {
        return Written.of(level).stream()
            .filter(each -> !each.bounded() || line.isPresent())
            .flatMap(each -> unread(each, level, line).stream())
            .findFirst();
      } catch (IllegalArgumentException exception) {
        // Parses refuses it
        return Optional.empty();
      }
    }

    /**
     * Gives why one declaration can't be read: a distribution no loaded
     * module registers, a bound its line can't read, or a {@code since} that
     * doesn't come before its {@code before}.
     *
     * @param written the declaration
     * @param level   the type it is written on
     * @param line    the line its bounds are read in, present when it has
     *                bounds
     * @return the refusal, or empty when it reads
     */
    private Optional<Reason.Declaration> unread(Written written, Type level, Optional<Catalog.Line> line) {
      Optional<Identity<Distribution>> unregistered = written.distributions().stream()
          .filter(identity -> Region.Distributions.registered(identity, named).isEmpty())
          .min(Comparator.comparing(Identity::canonical));
      if (unregistered.isPresent()) {
        return Optional.of(Reason.Declaration.of(ReadsUnder.class, level.display(),
            "%s applies to %s, which no loaded module registers.", unregistered.get().canonical())
            .withFix(new Fix.Help("Name a registered distribution, or register one by that identifier.")));
      }
      return line.flatMap(around -> unread(written.versions(), level, around));
    }

    /**
     * Gives why bounds can't be read in their line: a bound the line can't
     * read, or a {@code since} that doesn't come before its {@code before}.
     *
     * @param versions the versions, as written
     * @param level    the type they are written on
     * @param line     the line they are read in
     * @return the refusal, or empty when they read
     */
    private static Optional<Reason.Declaration> unread(Written.Versions versions, Type level, Catalog.Line line) {
      return switch (versions) {
        case Written.Versions.Unbounded _ -> Optional.empty();
        case Written.Versions.Since(String id) -> unversioned(level, line, "since", id);
        case Written.Versions.Before(String id) -> unversioned(level, line, "before", id);
        case Written.Versions.Between(String since, String before) -> unversioned(level, line, "since", since)
            .or(() -> unversioned(level, line, "before", before))
            .or(() -> crossed(level, line, since, before));
      };
    }

    /**
     * Refuses bounds holding no version: a {@code since} that doesn't come
     * before its {@code before}.
     *
     * @param level  the type they are written on
     * @param line   the line they are read in
     * @param since  the first version's id
     * @param before the id of the first version no longer within
     * @return the refusal, or empty when a version lies between them
     */
    private static Optional<Reason.Declaration> crossed(Type level, Catalog.Line line, String since, String before) {
      return Version.read(line.loaded(), since).order(Version.read(line.loaded(), before)) < 0
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(ReadsUnder.class, level.display(), """
              %1$s's @Applies(since = "%2$s", before = "%3$s") applies to no version, since %2$s doesn't come \
              before %3$s.""", since, before)
              .withFix(new Fix.Help("Swap them, or widen the range.")));
    }

    /**
     * Refuses a bound its line can't read.
     *
     * @param level the type it is written on
     * @param line  the line its bounds are read in
     * @param key   the element it is written in
     * @param bound the bound
     * @return the refusal, or empty when the line reads it
     */
    private static Optional<Reason.Declaration> unversioned(Type level, Catalog.Line line, String key, String bound) {
      try {
        Version.read(line.loaded(), bound);
        return Optional.empty();
      } catch (IllegalArgumentException exception) {
        return Optional.of(Reason.Declaration.of(ReadsUnder.class, level.display(),
            "%1$s's @Applies(%3$s = \"%2$s\") isn't a version %4$s reads: %5$s", bound, key,
            line.version().name(), exception.getMessage()));
      }
    }

    /**
     * Refuses what a declaration names outside where a type already applies,
     * in any part: distributions first, then versions, environments and
     * platforms.
     *
     * @param type      the type
     * @param level     the type the declaration is written on
     * @param nearer    what the declaration says, read on its own
     * @param enclosing where the type already applies
     * @return the refusal, or empty when it names nothing outside
     */
    private Optional<Reason.Declaration> outside(Type type, Type level, Scope nearer, Set<Scope> enclosing) {
      java.util.List<Type> distributions = nearer.distributions()
          .outside(enclosing.stream().map(Scope::distributions).toList());
      if (!distributions.isEmpty()) {
        return Optional.of(refusal(type, level, identified(enclosing.stream()
            .flatMap(each -> each.distributions().values().stream())
            .toList()), identified(distributions))
            .withFix(new Fix.Help("Name one of those, or one extending them, or lay it out in what it names.")));
      }
      java.util.List<Version<?>> versions = nearer.versions()
          .outside(enclosing.stream().map(Scope::versions).toList());
      if (!versions.isEmpty()) {
        return Optional.of(refusal(type, level,
            enclosing.stream()
                .map(each -> each.versions().toString())
                .distinct()
                .sorted()
                .collect(Collectors.joining(" or ")),
            versions.stream()
                .map(Version::id)
                .collect(Collectors.joining(", ")))
            .withFix(new Fix.Help("Name versions within those, or leave the bound out.")));
      }
      java.util.List<Environment> environments = nearer.environments()
          .outside(enclosing.stream().map(Scope::environments).toList());
      if (!environments.isEmpty()) {
        return Optional.of(refusal(type, level,
            enclosing.stream()
                .flatMap(each -> each.environments().values().stream())
                .map(Environment::name)
                .distinct()
                .sorted()
                .collect(Collectors.joining(", ")),
            environments.stream()
                .map(Environment::name)
                .sorted()
                .collect(Collectors.joining(", ")))
            .withFix(new Fix.Help("Name one of those, or leave the environments out.")));
      }
      java.util.List<cat.tabbie.sdk.target.Platform> platforms = nearer.platforms()
          .outside(enclosing.stream().map(Scope::platforms).toList());
      if (!platforms.isEmpty()) {
        return Optional.of(refusal(type, level,
            enclosing.stream()
                .flatMap(each -> each.platforms().values().stream())
                .map(cat.tabbie.sdk.target.Platform::toString)
                .distinct()
                .sorted()
                .collect(Collectors.joining(", ")),
            platforms.stream()
                .map(cat.tabbie.sdk.target.Platform::toString)
                .sorted()
                .collect(Collectors.joining(", ")))
            .withFix(new Fix.Help("Name one of those, or leave the platforms out.")));
      }
      return Optional.empty();
    }

    /**
     * Refuses a declaration naming something outside where a type already
     * applies.
     *
     * @param type    the type
     * @param level   the type the declaration is written on
     * @param applied what the type already applies to
     * @param outside what the declaration names outside it
     * @return the refusal, without a fix
     */
    private static Reason.Declaration refusal(Type type, Type level, String applied, String outside) {
      return level.equals(type)
          ? Reason.Declaration.of(ReadsUnder.class, type.display(),
              "%s applies only to %s, so its @Applies can't name %s.", applied, outside)
          : Reason.Declaration.of(ReadsUnder.class, type.display(),
              "%s applies only to %s, so the @Applies on %s can't name %s.", applied, level.display(), outside);
    }

    /**
     * Refuses a declaration sharing nothing with where a type already
     * applies.
     *
     * @param type  the type
     * @param level the type the declaration is written on
     * @return the refusal
     */
    private static Reason.Declaration nowhere(Type type, Type level) {
      return (level.equals(type)
          ? Reason.Declaration.of(ReadsUnder.class, type.display(),
              "%s applies nowhere, since its @Applies shares nothing with where it already applies.")
          : Reason.Declaration.of(ReadsUnder.class, type.display(),
              "%s applies nowhere, since the @Applies on %s shares nothing with where it already applies.",
              level.display()))
          .withFix(new Fix.Help("Name only what it already applies to."));
    }

    /**
     * Names distributions as a message does: by the identifier of each that
     * extends none of the others.
     *
     * @param distributions the distributions
     * @return their identifiers, sorted and joined
     */
    private String identified(Collection<Type> distributions) {
      return distributions.stream()
          .filter(each -> distributions.stream().noneMatch(other -> !other.equals(each) && each.is(other)))
          .map(each -> named.about(each).map(found -> found.identity().canonical()).orElseGet(each::display))
          .distinct()
          .sorted()
          .collect(Collectors.joining(", "));
    }
  }

  /**
   * Where a type applies, its bounds are read by every distribution there: a
   * scope bounding versions applies to the distributions it names, or that
   * where the type is laid out gives, and each reads the line the nearest
   * {@code @Catalog} around the declaration names, where its bounds are read.
   *
   * @param unders where each type applies
   * @param named  every registered type
   * @param lines  every line named
   * @param reads  the line each distribution reads
   */
  @Require(ReadsUnder.class)
  record DistributionsReadBoundsLine(
      @Require(ReadsUnder.class) @NonNull Relation<Under> unders,
      @Require(Registered.NamesIdentifier.class) @NonNull Relation<Registered.Named> named,
      @Require(Catalog.NamesOrderedVersion.class) @NonNull Relation<Catalog.Line> lines,
      @Require(Catalog.OneNearest.class) @NonNull Relation<Catalog.Reads> reads) implements Rule.Runtime.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Catalog.Line> line = lines.about(element);
      return Outcome.Verdict.of(line.flatMap(bounding -> unders.about(element).stream()
          .flatMap(under -> under.scopes().stream())
          .filter(scope -> !(scope.versions() instanceof Bounded.None))
          .flatMap(scope -> stranded(element, scope.distributions(), bounding).stream())
          .findFirst()));
    }

    /**
     * Refuses bounds where a distribution they apply to reads another line,
     * or where they apply to every distribution.
     *
     * @param element       the type
     * @param distributions the distributions the bounds apply to
     * @param line          the line the bounds are read in
     * @return the refusal, or empty when every distribution reads the line
     */
    private Optional<Reason.Declaration> stranded(
        Element element,
        Region.Distributions distributions,
        Catalog.Line line) {
      if (distributions.values().isEmpty()) {
        return Optional.of(Reason.Declaration.of(DistributionsReadBoundsLine.class, element.display(),
            "%s bounds versions in %s, but applies to every distribution, and not every one reads that line.",
            line.version().name())
            .withFix(new Fix.Help("Name the distributions it applies to, or lay it out in one.")));
      }
      java.util.List<String> strangers = distributions.values().stream()
          .filter(distribution -> reads.about(distribution)
              .filter(read -> read.line().version().equals(line.version()))
              .isEmpty())
          .map(distribution -> named.about(distribution)
              .map(each -> each.identity().canonical())
              .orElseGet(distribution::display))
          .distinct()
          .sorted()
          .toList();
      return strangers.isEmpty()
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(DistributionsReadBoundsLine.class, element.display(),
              "%s bounds versions in %s, but %s read theirs in another line.", line.version().name(),
              String.join(", ", strangers))
              .withFix(new Fix.Help("Give each line its own declaration.")));
    }
  }
}
