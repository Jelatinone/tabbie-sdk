package cat.tabbie.sdk.target;

/**
 * Represents a ternary state of compatibility between content and a
 * target.
 */
public enum Compatibility {

  /**
   * The available declaration explicitly supports the target.
   */
  SUPPORTED,

  /**
   * The target is not covered by the available declaration.
   */
  UNKNOWN,

  /**
   * A known structural constraint prevents use.
   */
  UNSUPPORTED
}
