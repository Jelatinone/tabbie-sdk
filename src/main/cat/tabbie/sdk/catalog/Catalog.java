package cat.tabbie.sdk.catalog;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.target.Version;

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
public @interface Catalog {

  /**
   * Returns the line's version type.
   *
   * @return the type, such as a record implementing {@code Version} of
   *         itself
   */
  Class<? extends Version<?>> value();
}
