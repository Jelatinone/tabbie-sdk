/**
 * The targets content is installed on. A {@link Target} declares one target: a
 * game {@link Version}, a runtime distribution, and a physical
 * {@link Environment}. A {@link Platform} is the kernel and architecture a
 * target runs on. {@link Compatibility} is the ternary outcome of matching
 * content against a target, and {@link Parity} records which multiplayer sides
 * content runs on.
 *
 * <p>
 * Versions are modelled after discovery; finding and loading them belongs to
 * providers.
 */
package cat.tabbie.sdk.target;
