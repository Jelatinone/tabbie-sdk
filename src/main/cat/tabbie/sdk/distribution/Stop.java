package cat.tabbie.sdk.distribution;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Asks a running Cat's game to stop: a void default method of a distribution,
 * such as one typing {@code stop}. Core waits the start's grace, then ends the
 * process. A distribution with no stop up what it extends is asked to end as
 * any process is. The nearest stop is the one a distribution uses, and a
 * distribution declares one at most.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Stop {
}
