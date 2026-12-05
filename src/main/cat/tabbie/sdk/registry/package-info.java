/**
 * Registrations and the registry. A type marked {@link Registered} is
 * registered as a type of the kind it extends, a distribution or a content
 * family, a distribution by its identifier too. While a module compiles, its
 * processor lists those types in the module's {@link Registration} index, and
 * core reads every module's index into a {@link Registry}, which reads each
 * registered type and every type nested in it as a {@link Declaration} and
 * checks it by the SDK's {@link Rule rules}, as the processors do while the
 * module compiles.
 */
package cat.tabbie.sdk.registry;
