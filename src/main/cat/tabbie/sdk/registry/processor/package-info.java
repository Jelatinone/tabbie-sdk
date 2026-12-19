/**
 * The annotation processor checking a module's declarations while it
 * compiles, and writing its registration index. javac finds it on the
 * processor path, where a module puts the SDK; the SDK compiles itself with it
 * too. It runs only in the compiler, so this package is not exported, and
 * nothing outside it sees a compiler type.
 *
 * <p>
 * {@link RuleProcessor} reads every type as a
 * {@link cat.tabbie.sdk.code.Type} and checks it by its compile
 * {@link cat.tabbie.sdk.rule.Rule rules}, the same rules the registry checks
 * when it loads a module, and lists what the rules declare in the module's
 * {@link cat.tabbie.sdk.registry.Registration} index. It knows no annotation.
 */
package cat.tabbie.sdk.registry.processor;
