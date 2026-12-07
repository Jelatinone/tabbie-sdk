package cat.tabbie.sdk.catalog;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.ParameterizedType;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;
import cat.tabbie.sdk.registry.Ruled;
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
 * line. A {@code @Catalog} that is no distribution's and that no bound within
 * it reads is refused.
 *
 * <p>
 * The type named implements {@code Version} of itself and has a public
 * constructor taking a version's id. Which versions exist is not this
 * annotation's concern; that is a provider's.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Catalog.OnDistributionOrBound.class, Catalog.NamesOrderedVersion.class})
public @interface Catalog {

  /**
   * Returns the line's version type.
   *
   * @return the type, such as a record implementing {@code Version} of
   *         itself
   */
  Class<? extends Version<?>> value();

  /**
   * {@code @Catalog} sits on a distribution, or around a bound that reads its
   * line.
   *
   * @param type the declared type
   */
  record OnDistributionOrBound(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.has(Catalog.class) && !type.is(Distribution.class) && !boundedWithin(type)
          ? Optional.of(Reason.Declaration.redundant(OnDistributionOrBound.class, type.display(), "Catalog",
              "it isn't a distribution, and nothing within it bounds versions"))
          : Optional.empty();
    }

    /**
     * Whether a type, a method of it, or a type within it, bounds versions
     * with {@code @Applies}.
     *
     * @param type the type
     * @return true when one does
     */
    private static boolean boundedWithin(Declaration.Type type) {
      return Stream.concat(Stream.<Declaration.Element>of(type), type.methods().stream())
          .anyMatch(element -> element.applies().stream()
              .anyMatch(written -> Stream.of("since", "before")
                  .flatMap(key -> written.string(key).stream())
                  .anyMatch(bound -> !bound.equals(Applies.ANY))))
          || type.nested().stream().anyMatch(OnDistributionOrBound::boundedWithin);
    }
  }

  /**
   * The type a {@code @Catalog} names reads and orders versions: it implements
   * {@code Version} of itself, and has a public constructor taking a
   * version's id. The processor checks the same while a module compiles.
   *
   * @param type   the declared type
   * @param loaded the type, as loaded
   */
  record NamesOrderedVersion(@NonNull Declaration.Type type, @NonNull Class<?> loaded) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      Catalog catalog = loaded.getAnnotation(Catalog.class);
      if (catalog == null) {
        return Optional.empty();
      }
      Class<? extends Version<?>> line = catalog.value();
      boolean ordered = Stream.of(line.getGenericInterfaces())
          .anyMatch(each -> each instanceof ParameterizedType parameterized
              && parameterized.getRawType() == Version.class
              && parameterized.getActualTypeArguments()[0] == line);
      boolean reads = Stream.of(line.getConstructors())
          .anyMatch(constructor -> List.of(constructor.getParameterTypes()).equals(List.of(String.class)));
      return ordered && reads ? Optional.empty() : Optional.of(refuse(type.display(), line.getSimpleName()));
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

}
