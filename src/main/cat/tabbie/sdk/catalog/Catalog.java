package cat.tabbie.sdk.catalog;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Modifier;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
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
@Ruled({ Catalog.OnRegisteredOrBound.class, Catalog.NamesOrderedVersion.class })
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
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      try {
        return type.has(Catalog.class) && !type.has(Registered.class) && !boundedWithin(type)
            ? Outcome.refused(Reason.Declaration.redundant(OnRegisteredOrBound.class, type.display(), "Catalog",
                "it isn't registered, and nothing within it bounds versions"))
            : Outcome.holds();
      } catch (IllegalArgumentException exception) {
        // Applies.Parses refuses a declaration that can't be parsed, where it is written
        return Outcome.holds();
      }
    }

    /**
     * Whether a type, a method of it, or a type within it, bounds versions
     * with {@code @Applies}.
     *
     * @param type the type
     * @return true when one does
     * @throws IllegalArgumentException when a declaration can't be parsed
     */
    private static boolean boundedWithin(Type type) {
      return Stream.concat(Stream.<Element>of(type), type.methods().stream())
          .anyMatch(element -> Applies.Written.of(element).stream().anyMatch(Applies.Written::bounded))
          || type.nested().stream().anyMatch(OnRegisteredOrBound::boundedWithin);
    }
  }

  /**
   * The type a {@code @Catalog} names reads and orders versions: it implements
   * {@code Version} of itself, and has a public constructor taking a
   * version's id. Every element within the type it sits on inherits its line,
   * the nearest's where several are around, so a declaration's bounds read
   * in the line around it.
   */
  record NamesOrderedVersion() implements Rule.Compile<Line> {

    @Override
    public Outcome<Line> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      Type version = type.annotation(Catalog.class).orElseThrow().types("value").getFirst();
      return ordered(version) && reads(version)
          ? Outcome.of(new Line(type, version))
          : Outcome.refused(refuse(type.display(), version.name()));
    }

    @Override
    public List<Element> inheritsFrom(@NonNull Element element) {
      return List.copyOf(element.around());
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
              && use.arguments().getFirst() instanceof Use.Declared argument && argument.type().equals(line));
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
          .anyMatch(constructor -> constructor.modifiers().contains(Modifier.PUBLIC)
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
   * The line a type's {@code @Catalog} names.
   *
   * @param about   the type
   * @param version the line's version type
   */
  record Line(@NonNull Type about, @NonNull Type version) implements Fact {

    /**
     * Returns the line's version type, as loaded.
     *
     * @return the version type
     * @throws IllegalStateException while its module compiles
     */
    @SuppressWarnings("unchecked")
    public Class<? extends Version<?>> loaded() {
      return (Class<? extends Version<?>>) version.reflected()
          .filter(Version.class::isAssignableFrom)
          .orElseThrow(() -> new IllegalStateException(String.format("%s isn't loaded.", version.display())));
    }
  }

  /**
   * The line a distribution's versions are read in: that of the nearest
   * {@code @Catalog} up what it extends, itself first.
   *
   * @param about the distribution
   * @param line  the line, and the type naming it
   */
  record Reads(@NonNull Type about, @NonNull Line line) implements Fact {

    /**
     * Reads a version in the line. Any id the line reads is a version, listed
     * anywhere or not.
     *
     * @param id the version's id
     * @return the version
     * @throws IllegalArgumentException when the line can't read the id,
     *                                  saying why
     */
    public Version<?> version(@NonNull String id) {
      return Version.read(line.loaded(), id);
    }
  }

  /**
   * A distribution reads one line at most: the nearest, and two equally near
   * can't both be it. What it extends may be another module's, so this waits
   * until every module is loaded.
   *
   * @param lines every line named
   */
  record OneNearest(@Require(NamesOrderedVersion.class) @NonNull Relation<Line> lines)
      implements Rule.Runtime<Reads> {

    @Override
    public Outcome<Reads> process(@NonNull Element element) {
      if (!(element instanceof Type type)) {
        return Outcome.holds();
      }
      Relation<Line> near = lines.nearest(Distribution.lineage(type));
      if (near.count() > 1) {
        return Outcome.refused(Reason.Declaration.tied(OneNearest.class, type.display(), "Catalog",
            near.stream().map(Line::about).map(Type::display).toList()));
      }
      return near.findFirst()
          .map(line -> Outcome.of(new Reads(type, line)))
          .orElseGet(Outcome::holds);
    }
  }
}
