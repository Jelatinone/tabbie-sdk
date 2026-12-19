/**
 * Registrations and the registry. A type marked {@link Registered} is
 * registered by its identifier, the same whatever it extends; what it extends
 * adds the rest, through that type's own rules. While a module compiles, its
 * processor lists those types in the module's {@link Registration} index, and
 * core reads every module's index into a {@link Registry}, which puts each
 * registered type and every type nested in it into one
 * {@link cat.tabbie.sdk.rule.Ordinance}, so what one module names in another is
 * found there, by the same rules the processor interprets while each compiles.
 */
package cat.tabbie.sdk.registry;
