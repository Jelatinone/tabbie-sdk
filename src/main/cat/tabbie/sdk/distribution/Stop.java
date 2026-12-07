package cat.tabbie.sdk.distribution;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.moment.Hook;
import cat.tabbie.sdk.moment.Verb;

/**
 * Asks a running Cat's game to stop: a void default method of a distribution,
 * such as one typing {@code stop}. Core waits the start's grace, then ends the
 * process. A distribution with no stop up what it extends is asked to end as
 * any process is. The nearest stop is the one a distribution uses, and a
 * distribution declares one at most. After any end, its {@link After} hooks
 * run.
 */
@Documented
@Verb
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Stop {

  /**
   * Marks a hook run live after any end of the Cat's game, a crash included,
   * on a distribution, a shape, a Collar kind or a value, such as a port
   * releasing itself. It is void. One that must run after another says a
   * higher order.
   */
  @Documented
  @Hook
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.METHOD)
  @interface After {

    /**
     * Returns the hook's order among its moment's hooks: lower runs first,
     * and hooks at the same order may run at the same time.
     *
     * @return the order, 1 by default
     */
    int order() default 1;
  }
}
