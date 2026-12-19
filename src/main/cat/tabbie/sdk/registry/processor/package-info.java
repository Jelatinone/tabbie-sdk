/**
 * The annotation processor checking a module's declarations while it
 * compiles, and writing its registration index. javac finds it on the
 * processor path, where a module puts the SDK; the SDK compiles itself with it
 * too. It runs only in the compiler, so this package is not exported, and
 * nothing outside it sees a compiler type.
 *
 * <p>
 * {@link RuleProcessor} puts every type into one
 * {@link cat.tabbie.sdk.rule.Ordinance}, which interprets the same compile
 * {@link cat.tabbie.sdk.rule.Rule rules} as the registry's does when it loads a
 * module, reports each refusal, and lists the registered types in the module's
 * {@link cat.tabbie.sdk.registry.Registration} index.
 */
package cat.tabbie.sdk.registry.processor;
