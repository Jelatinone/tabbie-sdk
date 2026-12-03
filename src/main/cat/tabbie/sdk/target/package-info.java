/**
 * The targets content is installed on. A {@link Target} is what a Coat runs: a
 * distribution by its identifier, one of its {@link Version versions} as its
 * catalog lists them, and an {@link Environment}. A {@link Platform} is the kernel and architecture a
 * target runs on. {@link Compatibility} is the ternary outcome of matching
 * content against a target, and {@link Parity} records which multiplayer sides
 * content runs on.
 *
 * <p>
 * Versions come from the catalogs modules contribute, each a distribution's
 * line in release order; refreshing them through providers comes later.
 */
package cat.tabbie.sdk.target;
