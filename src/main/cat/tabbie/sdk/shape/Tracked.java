package cat.tabbie.sdk.shape;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Keeps a shape: with the Coat, or with its Collar inside a Collar. Tracking
 * is declared only, like {@code git add}: outside Collars nothing is kept
 * unless a shape says so, and everything beneath a tracked folder is kept too.
 * It is refused where it changes nothing.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Tracked {
}
