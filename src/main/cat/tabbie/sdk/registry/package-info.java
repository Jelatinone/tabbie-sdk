/**
 * Registrations and the registry. A type marked {@link Registered} is
 * registered as a type of the registrable kind it extends, a distribution by
 * its identifier too. While a module compiles, its processor lists those
 * types, and every type declaring a contribution, in the module's
 * {@link Registration} index, and core reads every module's index into a
 * {@link Registry}, which reads each registered type and every type nested in
 * it as a {@link Declaration} and checks it by the SDK's {@link Rules}, as the
 * processors do while the module compiles.
 */
package cat.tabbie.sdk.registry;
