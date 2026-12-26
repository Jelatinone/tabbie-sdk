package cat.tabbie.sdk.moment;

import cat.tabbie.sdk.rule.Ruled;

/**
 * Stops a running Cat. Each {@link At} at the stop asks the game to stop, such
 * as by typing {@code stop}; then core waits the start's grace, and ends the
 * process. With nothing at it, the process is ended as any process is.
 *
 * <p>
 * A {@link Moment moment}'s {@code before} runs before the game is asked to
 * stop, and its {@code after} after any end of it, a crash included.
 */
@Ruled(Moment.AnyEnd.class)
public record Stop() implements Call {
}
