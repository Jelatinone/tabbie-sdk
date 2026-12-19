/**
 * Registrations and the registry. A type marked {@link Registered} is
 * registered by its identifier, the same whatever it extends; what it extends
 * adds the rest, through that type's own rules. While a module compiles, its
 * processor lists those types in the module's {@link Registration} index, and
 * core reads every module's index into a {@link Registry}, which reads each
 * registered type and every type nested in it as a
 * {@link cat.tabbie.sdk.code.Type Type} and checks it by the SDK's
 * {@link cat.tabbie.sdk.rule.Rule rules}, as the processors do while the module
 * compiles.
 */
package cat.tabbie.sdk.registry;
