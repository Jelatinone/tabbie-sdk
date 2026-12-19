package cat.tabbie.sdk.platform;

import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.modifier.Min;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * An amount of data, in bytes: memory, storage, or whatever a parameter's name
 * says it measures. As a parameter, it is kept as its count. Its units are
 * binary, as Java's {@code -Xmx} and Docker read them: a gigabyte is
 * 1024&sup3; bytes.
 *
 * @param count how many bytes, zero or more
 */
public record Bytes(@Parameter @Min(0) long count) {

  /**
   * Makes an amount of a number of units.
   *
   * @param amount how many units
   * @param unit   the unit
   * @return the amount, such as two gigabytes for {@code of(2, GIGABYTES)}
   * @throws ArithmeticException when it is more bytes than a long counts
   */
  public static Bytes of(long amount, @NonNull Unit unit) {
    return new Bytes(Math.multiplyExact(amount, unit.getBytes()));
  }

  /**
   * Returns how many whole units it is.
   *
   * @param unit the unit
   * @return the units, rounded down, such as 2048 for two gigabytes in
   *         megabytes
   */
  public long in(@NonNull Unit unit) {
    return count / unit.getBytes();
  }

  /**
   * A binary unit of bytes.
   */
  @Getter
  @AllArgsConstructor
  @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
  public enum Unit {

    /**
     * One byte.
     */
    BYTES(1),

    /**
     * 1024 bytes.
     */
    KILOBYTES(1L << 10),

    /**
     * 1024 kilobytes.
     */
    MEGABYTES(1L << 20),

    /**
     * 1024 megabytes.
     */
    GIGABYTES(1L << 30),

    /**
     * 1024 gigabytes.
     */
    TERABYTES(1L << 40);

    /**
     * How many bytes one is.
     *
     * @return how many bytes one is
     */
    long bytes;
  }
}
