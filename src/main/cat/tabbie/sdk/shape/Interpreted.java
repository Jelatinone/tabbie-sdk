package cat.tabbie.sdk.shape;

import java.util.List;
import java.util.Optional;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Rule;
import lombok.NonNull;

/**
 * What a shape is read as: the {@link Form}, or the patch, its kind's
 * {@code Of} names, its own or that of the nearest shape it extends.
 *
 * @param about the shape
 * @param as    the form or patch
 */
public record Interpreted(@NonNull Type about, @NonNull Type as) implements Fact {

  /**
   * Finds what a type is read as.
   *
   * @param type the type
   * @return what it is read as, or empty when nothing says
   */
  public static Optional<Interpreted> of(@NonNull Type type) {
    return type.lineage().stream()
        .flatMap(each -> own(each).stream())
        .findFirst()
        .map(as -> new Interpreted(type, as));
  }

  /**
   * Finds what a type itself says it is read as: the argument of the
   * {@code Of} it extends directly.
   *
   * @param type the type
   * @return the form or patch, or empty when it extends none
   */
  public static Optional<Type> own(@NonNull Type type) {
    return type.extended().stream()
        .filter(use -> use.is(Shaped.File.Of.class) || use.is(Shaped.Folder.Of.class)
            || use.is(Shaped.Files.Of.class) || use.is(Shaped.Folders.Of.class))
        .flatMap(use -> use.arguments().stream().findFirst().stream())
        .filter(Use.Declared.class::isInstance)
        .map(Use.Declared.class::cast)
        .map(Use.Declared::type)
        .findFirst();
  }

  /**
   * Returns the extensions its form reads.
   *
   * @return the extensions, the first being the one a file takes by default,
   *         empty when it is read as no form, or one naming none
   */
  public List<String> extensions() {
    return as.annotation(Form.Extension.class).map(each -> each.strings("value")).orElse(List.of());
  }

  /**
   * Gives what each shape is read as.
   */
  public record Finds() implements Rule.Compile<Interpreted> {

    @Override
    public Outcome<Interpreted> process(@NonNull Element element) {
      return element instanceof Type type
          ? Interpreted.of(type).<Outcome<Interpreted>>map(Outcome::of).orElseGet(Outcome::holds)
          : Outcome.holds();
    }
  }
}
