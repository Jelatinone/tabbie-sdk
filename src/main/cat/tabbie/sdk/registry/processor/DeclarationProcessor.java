package cat.tabbie.sdk.registry.processor;

import java.util.Set;
import javax.annotation.processing.RoundEnvironment;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rule;

/**
 * Checks a module's declarations while it compiles, by the SDK's
 * {@link Rule}: each type the compiler reads, and every type nested in it, is
 * read as a {@link Declaration} and checked, and each refusal is reported on
 * the type it names, with its reason's message. The registry checks the same
 * rules when it loads a module, so a module compiled without this processor
 * meets them there.
 */
public final class DeclarationProcessor extends Processor {

  /**
   * Creates the processor, as javac does when it finds it on the processor
   * path. A declaration may carry no annotation of the SDK's, as a shape's
   * redefinition without its marker does, so it reads every type.
   */
  public DeclarationProcessor() {
    super(Set.of("*"));
  }

  @Override
  protected void round(RoundEnvironment round) {
    Compiled.Model model = new Compiled.Model(elements);
    nested(round.getRootElements()).forEach(type -> Rule.checkAll(new Declaration(model.type(type)))
        .stream()
        .map(Reason::message)
        .forEach(message -> error(type, "%s", message)));
  }
}
