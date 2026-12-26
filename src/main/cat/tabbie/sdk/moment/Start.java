package cat.tabbie.sdk.moment;

import java.time.Duration;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import cat.tabbie.sdk.platform.Execution;
import cat.tabbie.sdk.rule.Ruled;
import lombok.NonNull;

/**
 * Starts a Cat. Core hands it, empty, to each {@link At} at the start, in
 * order, and runs what the last one returns says, as its {@link Running}. A
 * start that says nothing to run is refused.
 *
 * <p>
 * A {@link Moment moment}'s {@code before} runs before the game starts,
 * worked out with the plan, and refusing it refuses the start; its
 * {@code after} runs once the game is up.
 *
 * <p>
 * Any number of Cats may run at once, so nothing at a start may assume it is
 * the only one running.
 *
 * @param running what core runs, empty until an {@code At} says
 */
@Ruled({Moment.Planned.class, Moment.Refusable.class})
public record Start(@NonNull Optional<Running> running) implements Call {

  /**
   * Starts with nothing said yet, as core hands the first {@code At} the
   * start.
   */
  public Start() {
    this(Optional.empty());
  }

  /**
   * Says what core runs.
   *
   * @param running the process
   * @return the start, running it
   */
  public Start withRunning(@NonNull Running running) {
    return new Start(Optional.of(running));
  }

  /**
   * What a start says core runs. Core owns the one process it starts.
   */
  public sealed interface Running permits Running.Managed {

    /**
     * A process core starts and owns until it ends: it can type into it, knows
     * when it is up, and ends it.
     *
     * @param execution what core runs
     * @param ready     a regular expression an output line contains a match of
     *                  once the game is up, when the {@code after} of each
     *                  moment at the start runs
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
