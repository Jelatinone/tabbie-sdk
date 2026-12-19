package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.rule.Ruled;

/**
 * Keeps a {@link Document} in Home, once for every Cat on the machine, rather
 * than with a Cat, such as that a game's licence was accepted.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Ruled({Document.Placed.class, Document.OnePlace.class})
public @interface Home {
}
