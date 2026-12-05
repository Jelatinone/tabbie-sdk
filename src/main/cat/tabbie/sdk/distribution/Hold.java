package cat.tabbie.sdk.distribution;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.moment.Verb;

/**
 * Holds a running Cat's saving, so its files can be copied whole: a default
 * method of a distribution that talks to the game, such as Java's
 * {@code save-off} and {@code save-all flush}, and returns what is safe to
 * copy, as {@link Held}. Core copies it, then calls the distribution's
 * {@link Resume}, which a distribution that holds declares. A distribution
 * with no hold is copied only while stopped. The nearest hold is the one a
 * distribution uses, and a distribution declares one at most.
 */
@Documented
@Verb(returns = Hold.Held.class)
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Hold {

  /**
   * What a hold says is safe to copy.
   */
  sealed interface Held permits Held.Everything {

    /**
     * Every file of the Cat, as it stands while saving is held.
     */
    record Everything() implements Held {
    }
  }
}
