package cat.tabbie.sdk.shape;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.registry.Ruled;

/**
 * Keeps what it marks with the running copy, in the Bed, out of the Coat's
 * history: a shape's files are scratch, and a record the code keeps is kept
 * aside. It changes something where what it marks would otherwise be kept: a
 * record the code keeps, or a shape inside a patch, inside a tracked folder,
 * or redefining a tracked shape. It is refused where it changes nothing.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled(Tracked.class)
public @interface Untracked {
}
