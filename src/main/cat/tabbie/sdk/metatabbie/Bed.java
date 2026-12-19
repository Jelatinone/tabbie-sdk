package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.rule.Ruled;

/**
 * Keeps a {@link Document} aside in the Bed, with the running copy of a Cat and
 * out of its Coat's history, such as what is worth remembering between two runs
 * but not worth going back to.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Document.Placed.class, Document.OnePlace.class})
public @interface Bed {
}
