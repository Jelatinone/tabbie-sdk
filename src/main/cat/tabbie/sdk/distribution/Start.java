package cat.tabbie.sdk.distribution;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Duration;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import cat.tabbie.sdk.moment.Hook;
import cat.tabbie.sdk.moment.Verb;
import cat.tabbie.sdk.platform.Execution;
import lombok.NonNull;

/**
 * Starts a Cat: a default method of a distribution that says what core runs,
 * as a {@link Running}, and runs nothing itself. The nearest start up what a
 * distribution extends is the one it uses, and a distribution declares one at
 * most. Before the start, its {@link Before} hooks and guards are worked out
 * with the plan; once the game is up, its {@link After} hooks run.
 *
 * <p>
 * Any number of Cats may run at once, so nothing a start says may assume it
 * is the only one running.
 */
@Documented
@Verb(returns = Start.Running.class)
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Start {

  /**
   * Marks a hook worked out before each start, with the plan and before
   * anything applies, on a distribution, a shape or a patch, as a
   * default method. A void one acts, such as writing a file; one returning a
   * {@link Hook.Verdict} is a guard, and when it refuses, the start is
   * refused with its reason. A guard binds the types extending its own, so
   * overriding one is refused.
   */
  @Documented
  @Hook
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.METHOD)
  @interface Before {

    /**
     * Returns the hook's order among its moment's hooks: lower runs first,
     * and hooks at the same order may run at the same time.
     *
     * @return the order, 1 by default
     */
    int order() default 1;
  }

  /**
   * Marks a hook run once the game is up, on a distribution, a shape or a
   * patch, as a default method. A void one acts live, such as typing
   * into the game; one returning a {@link Hook.Verdict} is a guard, a promise
   * the build checks after every case that went ahead, which doesn't run on a
   * real Cat.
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

  /**
   * What a start says core runs. Core owns the one process it starts.
   */
  sealed interface Running permits Running.Managed {

    /**
     * A process core starts and owns until it ends: it can type into it, knows
     * when it is up, and ends it.
     *
     * @param execution what core runs
     * @param ready     a regular expression an output line contains a match of
     *                  once the game is up, when the {@code after} of
     *                  each moment at the start runs
     * @param grace     how long core waits, once it asks the game to stop,
     *                  before it ends the process
     */
    record Managed(@NonNull Execution execution, @NonNull String ready, @NonNull Duration grace) implements Running {

      /**
       * Checks the pattern is a regular expression and the grace is positive.
       *
       * @throws IllegalArgumentException when the pattern does not compile, or
       *                                  the grace is not positive
       */
      public Managed {
        try {
          Pattern.compile(ready);
        } catch (PatternSyntaxException exception) {
          throw new IllegalArgumentException("A start's ready line is a regular expression.", exception);
        }
        if (grace.isNegative() || grace.isZero()) {
          throw new IllegalArgumentException("A start's grace is positive.");
        }
      }

      /**
       * Runs a process with a minute's grace.
       *
       * @param execution what core runs
       * @param ready     a regular expression an output line contains a match
       *                  of once the game is up
       * @throws IllegalArgumentException when the pattern does not compile
       */
      public Managed(@NonNull Execution execution, @NonNull String ready) {
        this(execution, ready, Duration.ofMinutes(1));
      }
    }
  }
}
