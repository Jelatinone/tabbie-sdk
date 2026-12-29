package cat.tabbie.sdk.form;

import java.io.IOException;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Modifier;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.failure.Refusal;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.tree.Shape;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * One shape read in a format, such as a file read as JSON or an archive read
 * as the entries it holds. A form is made from its shape by a {@link Factory},
 * through {@link Shape#as(Factory)}, and stays bound to it: chaining is the
 * norm, as in
 * {@code source.as(Archive::of).file("manifest.json").as(Json::of)}.
 * Making a form reads only what it needs to know the shape is in its format,
 * and refuses with a {@link Refusal} whose {@link Reason.Content} names the
 * shape and the form: {@link Reason.Content.Unreadable} when the shape is not
 * in the format, {@link Reason.Content.Malformed} when it is but is broken,
 * and {@link Reason.Content.Unsupported} when it uses what the form does not
 * read.
 *
 * <p>
 * A form reads a value from its shape, or, for an archive, is itself a
 * directory of {@link cat.tabbie.sdk.tree.Entry entries}. Forms are classes,
 * so typed forms extend general ones, as a pack's manifest extends JSON. The
 * SDK ships {@link Text}, the line view a
 * {@link cat.tabbie.sdk.revision.Revision.Diff Diff} reads through,
 * {@link Json} and {@link Archive}; other formats live in the modules that
 * read them. A form names the file extensions it reads with
 * {@link Extension}, so the shapes reading it name their files without one.
 *
 * <p>
 * A form marks the factory a shape read in it is made with, by
 * {@code form()}, with {@link Auto @Auto}, such as {@code Json.of}. Any other
 * {@link Factory}, such as {@link Text#in(java.nio.charset.Charset)} or a
 * lambda, reads a shape another way, through {@code form(Factory)} or
 * {@link Shape#as(Factory)}.
 */
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PROTECTED, makeFinal = true)
public abstract class Form {

  /**
   * The shape this form reads.
   */
  Shape shape;

  /**
   * Returns the shape this form reads.
   *
   * @return the shape
   */
  @NonNull
  public Shape shape() {
    return shape;
  }

  /**
   * Names the file extensions a form reads, without their dots. The first is
   * the one a file Tabbie creates in the form gets. A shape reading the form
   * names its file without the extension, and may ask for another one it
   * reads with {@code @Shaped(extension)}. A form reading a folder names
   * none.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.TYPE)
  public @interface Extension {

    /**
     * Returns the extensions the form reads, the one Tabbie writes first.
     *
     * @return the extensions, at least one, such as {@code json}
     */
    String[] value();
  }

  /**
   * Makes a form from a shape, such as {@code Json::of}, or any expression
   * reading one, such as a lambda. {@link Shape#as(Factory)} takes one making
   * a form; a shape read in a form takes one making what the shape is read
   * as, so the compiler checks the two agree.
   *
   * @param <Interpreted> the form's type
   */
  @FunctionalInterface
  public interface Factory<Interpreted> {

    /**
     * Reads a shape in this factory's form.
     *
     * @param shape the shape to read
     * @return the form, bound to the shape
     * @throws Refusal     with a {@link Reason.Content} when the shape is not
     *                     in the form, or is but cannot be read
     * @throws IOException when the shape cannot be read
     */
    @NonNull
    Interpreted of(@NonNull Shape shape) throws IOException;
  }

  /**
   * Returns the factory a form marks {@link Auto @Auto}, which a shape read in
   * it is made with.
   *
   * @param <Interpreted> the form's type
   * @param form          the form's type
   * @return the factory
   * @throws IllegalArgumentException when the form marks none
   */
  public static <Interpreted extends Form> Factory<Interpreted> auto(@NonNull Class<Interpreted> form) {
    java.lang.reflect.Method marked = Arrays.stream(form.getDeclaredMethods())
        .filter(method -> method.isAnnotationPresent(Auto.class))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException(String.format("%s marks no factory with @Form.Auto.",
            form.getName())));
    MethodHandle made;
    try {
      made = MethodHandles.publicLookup().unreflect(marked);
    } catch (IllegalAccessException exception) {
      throw new IllegalArgumentException(String.format("%s's @Form.Auto factory isn't public.", form.getName()),
          exception);
    }
    return shape -> {
      try {
        return form.cast(made.invoke(shape));
      } catch (IOException | RuntimeException | Error exception) {
        throw exception;
      } catch (Throwable exception) {
        throw new IllegalStateException(String.format("%s's @Form.Auto factory failed.", form.getSimpleName()),
            exception);
      }
    };
  }

  /**
   * Marks the factory a shape read in a form is made with, by
   * {@code form()}: a public static method of the form, taking a shape and
   * returning the form, whatever it is called. A form marks one at most, and
   * one a shape reads marks one, by
   * {@link cat.tabbie.sdk.shape.Shaped.FormMadeAutomatically}. Any other
   * factory reads a shape another way, through {@code form(Factory)}.
   */
  @Documented
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.METHOD)
  @Ruled({Auto.MakesItsForm.class, Auto.OnePerForm.class})
  public @interface Auto {

    /**
     * What {@code @Auto} marks makes its form from a shape: it is public and
     * static, takes a {@link Shape}, and returns the form it is written in.
     */
    record MakesItsForm() implements Rule.Compile.Check {

      @Override
      public Outcome.Verdict<Refused> process(@NonNull Element element) {
        return element instanceof Method method && !makes(method)
            ? Outcome.refused(Reason.Declaration.of(MakesItsForm.class, method.display(),
                "%s is marked @Form.Auto, but doesn't make %s from a shape.", method.declaring().name())
                .withFix(new Fix.Write(String.format("@Form.Auto public static %s of(@NonNull Shape shape)",
                    method.declaring().name()))))
            : Outcome.holds();
      }

      /**
       * Whether a method makes the form it is written in from a shape.
       *
       * @param method the method
       * @return true when it is public and static, takes a {@link Shape},
       *         and returns the form
       */
      private static boolean makes(Method method) {
        Type form = method.declaring();
        return form.is(Form.class) && method.modifiers().containsAll(Set.of(Modifier.PUBLIC, Modifier.STATIC))
            && method.arguments().size() == 1 && method.arguments().getFirst().is(Shape.class)
            && method.returns() instanceof Use.Declared returned && returned.type().equals(form);
      }
    }

    /**
     * A form marks one factory {@code @Auto}, since {@code form()} makes it
     * with one.
     */
    record OnePerForm() implements Rule.Compile.Check {

      @Override
      public Outcome.Verdict<Refused> process(@NonNull Element element) {
        if (!(element instanceof Method method)) {
          return Outcome.holds();
        }
        List<Method> marked = method.declaring().methods().stream().filter(each -> each.has(Auto.class)).toList();
        return marked.size() > 1 && !marked.getFirst().equals(method)
            ? Outcome.refused(Reason.Declaration.of(OnePerForm.class, method.display(),
                "%s is marked @Form.Auto, but so is %s, and form() makes a form with one.",
                marked.getFirst().display())
                .withFix(new Fix.Help("Leave @Form.Auto on one, and read with the other through form(Factory).")))
            : Outcome.holds();
      }
    }
  }
}
