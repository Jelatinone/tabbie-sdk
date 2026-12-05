package cat.tabbie.sdk.catalog;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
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
@Ruled(Catalog.Check.class)
public @interface Catalog {

  /**
   * Returns the line's version type.
   *
   * @return the type, such as a record implementing {@code Version} of
   *         itself
   */
  Class<? extends Version<?>> value();

  /**
   * The rules of {@code @Catalog}: only on a distribution, or around a bound,
   * and naming a type that reads and orders versions.
   */
  final class Check implements Rule {

    /**
     * Makes the rule, as {@link Rule} does, once, by this constructor.
     */
    public Check() {
    }

    @Override
    public Stream<Reason.Declaration> check(@NonNull Declaration declaration) {
      Declaration.Type type = declaration.type();
      return type.has(Catalog.class) && !type.is(Distribution.class) && !Applies.Check.boundedWithin(type)
          ? Stream.of(new Reason.Declaration.Idle(type.display(), "Catalog",
              "it isn't a distribution, and nothing within it bounds versions"))
          : Stream.empty();
    }
  }

  /**
   * Why a declaration breaks these rules.
   */
  sealed interface Refusal extends Reason.Declaration {

    /**
     * A {@code @Catalog} naming a type that can't read and order versions: one
     * that isn't a {@link cat.tabbie.sdk.target.Version} of itself, or has no
     * public constructor taking a version's id.
     *
     * @param declaration the type carrying {@code @Catalog}
     * @param line        the type it names
     */
    record Unordered(@NonNull String declaration, @NonNull String line) implements Refusal {

      @Override
      public String message() {
        return String.format("""
            %s's @Catalog names %s, which can't read and order versions. Make it implement Version<%s>, with a \
            public constructor taking the version's id.""", declaration, line, line);
      }
    }
  }

}
