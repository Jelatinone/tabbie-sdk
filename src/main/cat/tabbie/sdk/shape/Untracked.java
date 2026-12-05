package cat.tabbie.sdk.shape;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.registry.Ruled;

/**
 * Leaves a shape as scratch, with the Cat, where something around it is kept:
 * inside a Collar, inside a tracked folder, or redefining a tracked shape. It
 * is refused where it changes nothing.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled(Tracked.Check.class)
public @interface Untracked {
}
