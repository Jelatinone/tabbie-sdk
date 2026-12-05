/**
 * The annotation processors checking a module's declarations while it
 * compiles, and writing its registration index. javac finds them on the
 * processor path, where a module puts the SDK; the SDK compiles itself with
 * them too. They run only in the compiler, so this package is not exported,
 * and nothing outside it sees a compiler type.
 *
 * <p>
 * {@link Processor} holds what every processor shares: the annotations it
 * reads, the compiler's utilities and reporting errors. Each subject's
 * processor holds only its own rules: {@link DeclarationProcessor} reads every
 * type as a {@link cat.tabbie.sdk.registry.Declaration} and checks it by the
 * SDK's {@link cat.tabbie.sdk.registry.Rule rules}, the same rules the registry
 * checks when it loads a module, and {@link RegistrationProcessor} checks what
 * a module registers, writing the registration index listing it.
 */
package cat.tabbie.sdk.registry.processor;
