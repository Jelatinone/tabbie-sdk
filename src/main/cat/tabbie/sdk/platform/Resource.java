package cat.tabbie.sdk.platform;

import cat.tabbie.sdk.failure.Refusal;
import cat.tabbie.sdk.moment.Moment;
import cat.tabbie.sdk.moment.Start;
import lombok.NonNull;

/**
 * Something a Cat takes from the {@link Machine} running it, for as long as it
 * runs. It claims itself: as a parameter's type, each one a Cat's parameters
 * hold is a moment before each start, so nothing is written by the author, and
 * the claim lasts until the run ends, however it ends.
 *
 * <p>
 * Core's machines handle each kind of resource, so the kinds are sealed: a
 * new one doesn't compile until every machine handles it.
 */
public sealed interface Resource extends Moment<Start> permits Port {

  /**
   * Claims this resource for the run, before the start, as it is planned.
   *
   * @param start the start
   * @throws Refusal when the machine can't give it, saying why
   */
  @Override
  default void before(@NonNull Start start) throws Refusal {
    Machine.current().claim(this);
  }
}
