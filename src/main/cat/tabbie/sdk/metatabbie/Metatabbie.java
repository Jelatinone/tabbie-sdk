package cat.tabbie.sdk.metatabbie;

/**
 * A record Tabbie keeps. Its key is its owner's registered identifier, a
 * slash, and its own simple name in kebab case, such as
 * {@code minecraft-java:base/settings}: its owner is the outermost registered
 * type around it, whose scope it shares. Where it is kept follows from where
 * it is declared: in a distribution, on the Coat; in a Collar kind, or marked
 * {@link cat.tabbie.sdk.shape.Collared @Collared}, on each Collar; and marked
 * {@link cat.tabbie.sdk.shape.Untracked @Untracked}, aside in the Bed.
 */
public interface Metatabbie {

  /**
   * A record users set. Every component has a default, from a public
   * constructor taking nothing, so it is never missing. It resolves through
   * levels: its defaults, then the Coat, then, for one kept on each Collar,
   * that Collar, the more specific winning, each level keeping only what is
   * set on it. A Cat's parameters travel with it, so one is never
   * {@code @Untracked}.
   */
  interface Parameter extends Metatabbie {
  }
}
