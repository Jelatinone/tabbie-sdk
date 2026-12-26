package cat.tabbie.sdk.platform;

import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.modifier.Max;
import cat.tabbie.sdk.modifier.Min;
import lombok.NonNull;

/**
 * A network port a game listens on: a {@link Resource}, which claims itself
 * on the {@link Machine} before each start, for as long as the run lasts, with
 * nothing written by the author. As a parameter, it is kept as its number, in
 * a file and on the Coat; its protocol is the declaration's, from the
 * parameter's default.
 *
 * @param number   the port's number, from 1 to 65535
 * @param protocol the protocol the game listens with
 */
public record Port(@Parameter @Min(1) @Max(65535) int number, @NonNull Protocol protocol) implements Resource {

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
