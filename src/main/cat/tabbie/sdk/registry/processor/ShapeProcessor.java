package cat.tabbie.sdk.registry.processor;

import java.util.Set;
import javax.annotation.processing.RoundEnvironment;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.registry.Rules;

/**
 * Checks a module's shapes while it compiles, by the SDK's {@link Rules}: each
 * type the compiler reads, and every type nested in it, is read as a
 * {@link Declaration} and checked, and each refusal is reported on the type it
 * names, with its reason's message. The registry checks the same rules when
 * it loads a module, so a module compiled without this processor meets them
 * there.
 */
public final class ShapeProcessor extends Processor {

  /**
   * Creates the processor, as javac does when it finds it on the processor
   * path. A shape may carry no annotation of the SDK's, as a redefinition
   * without its marker does, so it reads every type.
   */
  public ShapeProcessor() {
    super(Set.of("*"));
  }

  @Override
  protected void round(RoundEnvironment round) {
    nested(round.getRootElements()).forEach(type -> Rules.check(new Declaration(new Compiled(type, elements, types)))
        .stream()
        .map(Reason::message)
        .forEach(message -> error(type, "%s", message)));
  }
}
