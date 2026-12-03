/**
 * Registrations and the registry. A type marked {@link Registered} is
 * registered as a type of the registrable kind it extends, a distribution by
 * its identifier too. While a module compiles, its processor lists those
 * types, and every type declaring a contribution, in the module's
 * {@link Registration} index, and core reads every module's index into a
 * {@link Registry}. A {@link Declaration} is how one declared type is read,
 * and the SDK's {@link Rules} check it.
 */
package cat.tabbie.sdk.registry;
