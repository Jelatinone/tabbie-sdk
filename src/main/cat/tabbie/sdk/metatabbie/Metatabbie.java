package cat.tabbie.sdk.metatabbie;

/**
 * A record Tabbie keeps for the code that writes it, rather than a value
 * users set, which is a {@link Parameter}. Its key is its owner's registered
 * identifier, a slash, and its own simple name in kebab case, such as
 * {@code minecraft-java:base/eula-accepted}: its owner is the outermost
 * registered type around it, whose scope it shares. Where it is kept follows
 * from where it is declared: in a distribution, on the Coat; in a Collar kind,
 * or marked {@link cat.tabbie.sdk.shape.Collared @Collared}, on each Collar;
 * and marked {@link cat.tabbie.sdk.shape.Untracked @Untracked}, aside in the
 * Bed.
 */
public interface Metatabbie {
}
