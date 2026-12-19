package cat.tabbie.sdk.catalog;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.AccessFlag;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.registry.Claim;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.registry.Registry;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.target.Applies;
import cat.tabbie.sdk.target.Version;
import lombok.NonNull;

/**
 * Names the line versions are written in: the {@link Version} type reading
 * and ordering them.
 *
 * <p>
 * On a distribution, it names the line of the distribution's own versions. A
 * distribution reads the nearest one up what it extends, so one on a game's
 * base serves every distribution of the game, and a distribution with a line
 * of its own, such as a proxy's, names its own. Two equally near are refused.
 *
 * <p>
 * On any other type, it names the line the {@code @Applies} bounds written
 * within it are read in, which is never inferred from the distributions they
 * name: a bound is read in the nearest {@code @Catalog} on its declaration or
 * a type around it, and every distribution its region names must read that
 * line. A {@code @Catalog} on a type that isn't registered, and that no bound
 * within it reads, is refused.
 *
 * <p>
 * The type named implements {@code Version} of itself and has a public
 * constructor taking a version's id. Which versions exist is not this
 * annotation's concern; that is a provider's.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Catalog.OnRegisteredOrBound.class, Catalog.NamesOrderedVersion.class, Catalog.Claims.class})
public @interface Catalog {

  /**
   * Returns the line's version type.
   *
   * @return the type, such as a record implementing {@code Version} of
   *         itself
   */
  Class<? extends Version<?>> value();

  /**
   * {@code @Catalog} sits on a registered type, or around a bound that reads
   * its line.
   */
  record OnRegisteredOrBound() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      return type.has(Catalog.class) && !type.has(Registered.class) && !boundedWithin(type)
          ? Optional.of(Reason.Declaration.redundant(OnRegisteredOrBound.class, type.display(), "Catalog",
              "it isn't registered, and nothing within it bounds versions"))
          : Optional.empty();
    }

    /**
     * Whether a type, a method of it, or a type within it, bounds versions
     * with {@code @Applies}.
     *
     * @param type the type
     * @return true when one does
     */
    private static boolean boundedWithin(Type type) {
      return Stream.concat(Stream.<Element>of(type), type.methods().stream())
          .anyMatch(element -> Applies.Region.written(element).stream()
              .anyMatch(written -> Stream.of("since", "before")
                  .flatMap(key -> written.string(key).stream())
                  .anyMatch(bound -> !bound.equals(Applies.ANY))))
          || type.nested().stream().anyMatch(OnRegisteredOrBound::boundedWithin);
    }
  }

  /**
   * The type a {@code @Catalog} names reads and orders versions: it implements
   * {@code Version} of itself, and has a public constructor taking a
   * version's id.
   */
  record NamesOrderedVersion() implements Rule.Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Optional.empty();
      }
      return type.annotation(Catalog.class)
          .flatMap(catalog -> catalog.types("value").stream().findFirst())
          .filter(line -> !ordered(line) || !reads(line))
          .map(line -> refuse(type.display(), line.name()));
    }

    /**
     * Whether a type is a version of itself, so it orders its own versions.
     *
     * @param line the type
     * @return true when it implements {@code Version} of itself
     */
    private static boolean ordered(Type line) {
      return line.extended().stream()
          .anyMatch(use -> use.is(Version.class) && use.arguments().size() == 1
              && use.arguments().getFirst().qualified().equals(line.qualified()));
    }

    /**
     * Whether a type reads a version from its id: a public constructor taking
     * one string.
     *
     * @param line the type
     * @return true when it has one
     */
    private static boolean reads(Type line) {
      return line.constructors().stream()
          .anyMatch(constructor -> constructor.flags().contains(AccessFlag.PUBLIC)
              && constructor.arguments().size() == 1 && constructor.arguments().getFirst().is(String.class));
    }

    /**
     * Refuses a {@code @Catalog} naming a type that can't read and order
     * versions, as the processor does too.
     *
     * @param declaration the type carrying it
     * @param line        the type it names, by simple name
     * @return the refusal
     */
    public static Reason.Declaration refuse(@NonNull String declaration, @NonNull String line) {
      return Reason.Declaration.of(NamesOrderedVersion.class, declaration,
          "%s's @Catalog names %s, which can't read and order versions.", line)
          .withFix(new Fix.Help(String.format(
              "Make it implement Version<%s>, with a public constructor taking the version's id.", line)));
    }
  }


  /**
   * Claims the line a type's {@code @Catalog} names, as the registry loads
   * it.
   *
   * @param catalog the annotation
   * @param loaded  the type carrying it, as loaded
   */
  @Require(NamesOrderedVersion.class)
  record Claims(@NonNull Catalog catalog, @NonNull Class<?> loaded) implements Rule.Runtime<Line> {

    @Override
    public Outcome<Line> process(@NonNull Element element) {
      return Outcome.of(new Line(loaded, catalog.value()));
    }
  }

  /**
   * A distribution reads one nearest {@code @Catalog} up what it extends: two
   * equally near can't both be its line.
   *
   * @param loaded   the distribution, as loaded
   * @param registry the registry
   */
  record OneNearest(@NonNull Class<?> loaded, @NonNull Registry registry) implements Rule.Runtime.Check {

    @Override
    public Optional<Reason> refusal(@NonNull Element element) {
      try {
        Line.catalogued(registry, loaded);
        return Optional.empty();
      } catch (Violation violation) {
        return Optional.of(violation.reason());
      }
    }
  }

  /**
   * The line a type's {@code @Catalog} names, claimed for that type.
   *
   * @param declarer the type carrying it
   * @param version  the line's version type
   */
  record Line(@NonNull Class<?> declarer, @NonNull Class<? extends Version<?>> version) implements Claim {

    @Override
    public String name() {
      return declarer.getName();
    }

    /**
     * Finds the type whose {@code @Catalog} a distribution reads: the
     * nearest declaring one up what it extends.
     *
     * @param registry the registry
     * @param id       the distribution's identifier
     * @return the declaring type, or empty when the distribution reads none
     *         or none is registered by it
     */
    public static Optional<Class<?>> catalogued(@NonNull Registry registry, @NonNull Identity<Distribution> id) {
      return Registered.Id.named(registry, id, Distribution.class).flatMap(type -> catalogued(registry, type));
    }

    /**
     * Finds the nearest type up what a distribution extends, itself first,
     * that names a line.
     *
     * @param registry the registry
     * @param type     the distribution's type
     * @return the type naming it, or empty when none does
     * @throws Violation with {@link Reason.Registry.Duplicate} when two are
     *                   equally near
     */
    public static Optional<Class<?>> catalogued(@NonNull Registry registry, @NonNull Class<?> type) {
      List<Class<?>> declarers = registry.claimed(Line.class).stream().<Class<?>>map(Line::declarer).toList();
      for (List<Class<?>> level : Distribution.levels(type)) {
        List<Class<?>> holding = level.stream().filter(declarers::contains).toList();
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
     * Returns the line a distribution's versions are read in.
     *
     * @param registry the registry
     * @param id       the distribution's identifier
     * @return its line's version type, empty when it reads none
     */
    public static Optional<Class<? extends Version<?>>> line(@NonNull Registry registry,
        @NonNull Identity<Distribution> id) {
      return catalogued(registry, id).flatMap(declarer -> registry.claimed(Line.class).stream()
          .filter(each -> each.declarer().equals(declarer))
          .<Class<? extends Version<?>>>map(Line::version)
          .findFirst());
    }

    /**
     * Reads a version of a distribution in its line. Any id the line reads is
     * a version, listed anywhere or not.
     *
     * @param registry the registry
     * @param id       the distribution's identifier
     * @param version  the version's id
     * @return the version, or empty when the distribution reads no line
     * @throws IllegalArgumentException when the line can't read the id,
     *                                  saying why
     */
    public static Optional<Version<?>> version(@NonNull Registry registry, @NonNull Identity<Distribution> id,
        @NonNull String version) {
      return line(registry, id).map(line -> Version.read(line, version));
    }
  }
}
