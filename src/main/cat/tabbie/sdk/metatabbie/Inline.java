package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.shape.Shaped;
import lombok.NonNull;

/**
 * Writes the parameters of the {@link Patch patch} a parameter names into the
 * file the parameter is kept in, under their own keys, beside the file's own:
 * a server's {@code level-name} names the World it runs, and that World's
 * difficulty and game mode are written into its {@code server.properties}.
 * Without it, a parameter naming a patch keeps only the patch's name. Core
 * writes them before each run, and reads them back on import, as it does the
 * file's own; no key may be the file's own too, as
 * {@link Parameter.KeysUnique} says. It sits only on such a parameter, by its
 * own rule beside it here.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@Ruled(Inline.OnPatchInFile.class)
public @interface Inline {

  /**
   * It sits on a parameter of a shape whose file keeps keys, naming one
   * patch.
   */
  record OnPatchInFile() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Parameter.Declared> site = Parameter.Declared.site(element);
      if (site.isEmpty()) {
        return Outcome.refused(Reason.Declaration.of(OnPatchInFile.class, element.display(),
            "%s is inlined, but isn't a parameter.")
            .withFix(new Fix.Help("Mark it @Parameter, or remove @Inline.")));
      }
      if (!Patch.reference(site.get().type())) {
        return Outcome.refused(Reason.Declaration.of(OnPatchInFile.class, element.display(),
            "%s is inlined, but its type, %s, isn't one patch.", site.get().type().named())
            .withFix(new Fix.Help("Type it with one patch, or remove @Inline.")));
      }
      return site.get().holder().filter(type -> type.is(Shaped.File.class)).isPresent()
          ? Outcome.holds()
          : Outcome.refused(Reason.Declaration.of(OnPatchInFile.class, element.display(),
              "%s is inlined, but isn't kept in a file.")
              .withFix(new Fix.Help("Declare it on a shape whose file keeps keys, or remove @Inline.")));
    }
  }
}
