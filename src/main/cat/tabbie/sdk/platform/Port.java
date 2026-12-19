package cat.tabbie.sdk.platform;

import cat.tabbie.sdk.distribution.Start;
import cat.tabbie.sdk.distribution.Stop;
import cat.tabbie.sdk.failure.Refusal;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.modifier.Max;
import cat.tabbie.sdk.modifier.Min;
import lombok.NonNull;

/**
 * A network port a game listens on: a {@link Resource}, claimed on the
 * {@link Machine} before each start and released after any end, with nothing
 * written by the author. As a parameter, it is kept as its number, in a file
 * and on the Coat; its protocol is the declaration's, from the parameter's
 * default.
 *
 * @param number   the port's number, from 1 to 65535
 * @param protocol the protocol the game listens with
 */
public record Port(@Parameter @Min(1) @Max(65535) int number, @NonNull Protocol protocol) implements Resource {

  /**
   * Claims the port before each start, before any shape's hooks.
   *
   * @throws Refusal when the port is taken, or no Cat runs here
   */
  @Start.Before
  public void claim() throws Refusal {
    Machine.current().claim(this);
  }

  /**
   * Releases the port after any end, a crash included.
   */
  @Stop.After
  public void release() {
    Machine.current().release(this);
  }

  /**
   * The protocol a port listens with.
   */
  public enum Protocol {

    /**
     * Transmission Control Protocol (TCP).
     */
    TCP,

    /**
     * User Datagram Protocol (UDP).
     */
    UDP
  }
}
