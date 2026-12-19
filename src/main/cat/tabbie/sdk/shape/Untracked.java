package cat.tabbie.sdk.shape;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.rule.Ruled;

/**
 * Leaves a shape's files out of the Coat's history: they are scratch, kept only
 * with the running copy. It changes something where they would otherwise be
 * kept: in a shape inside a patch, inside a tracked folder, or redefining a
 * tracked shape. It is refused where it changes nothing.
 *
 * <p>
 * It is about files alone. A file's
 * {@link cat.tabbie.sdk.metatabbie.Parameter parameters} are kept where they
 * would be without it, and the file is written from them; a document kept aside
 * says {@link cat.tabbie.sdk.metatabbie.Bed @Bed}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled(Tracked.class)
public @interface Untracked {
}
