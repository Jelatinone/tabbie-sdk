package cat.tabbie.sdk.shape;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.registry.Ruled;

/**
 * Makes a shape one per Collar, for the type written right after it, as Java
 * reads a type annotation:
 * <ul>
 * <li>on a File or Folder, one node per Collar, its path's {@code %s} the
 * Collar's name, in any part;</li>
 * <li>on a Files or Folders, one whole list per Collar: the Collar's
 * {@code %s} in a folder before the last part, and each element's in the
 * last, such as {@code {"inventories", "%s", "%s"}};</li>
 * <li>in {@code Folders.Of<@Collared World>}, each element a different
 * Collar's, named by it, such as a client's {@code {"saves", "%s"}}.</li>
 * </ul>
 * Everything inside a Collar is one per Collar already, so it is never
 * written there.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.TYPE_USE})
@Ruled(Shaped.Check.class)
public @interface Collared {
}
