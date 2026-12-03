package cat.tabbie.sdk.catalog;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks the method giving a distribution's version line: every version of the
 * game it runs, such as Mojang's releases and snapshots for every Java
 * distribution. A distribution reads the nearest catalog up what it extends,
 * so one declared on a game's base serves every distribution of the game, and
 * a distribution with a line of its own, such as a proxy's, declares its own.
 *
 * <p>
 * The method is static, takes nothing, and returns {@code List<Version>} in
 * release order, oldest first, each version's identifier unqualified and
 * listed once. A version without a release number of its own may carry one
 * the catalog gives it, such as a week snapshot taking the number of the
 * release it leads to; bounds read versions by those numbers. The registry
 * calls each catalog once, when it loads, and refuses two catalogs equally
 * near a distribution. Refreshing a catalog through a provider is not this
 * annotation's concern.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Catalog {
}
