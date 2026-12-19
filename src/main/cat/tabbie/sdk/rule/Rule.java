package cat.tabbie.sdk.rule;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import lombok.NonNull;

/**
 * One part of processing, declared by the annotation or type that names it
 * with {@link Ruled}. The walk processes a rule at each element it runs at
 * and keeps its {@link Outcome}: nothing, a part other rules read, or a
 * refusal saying what is wrong and how to put it right.
 *
 * <p>
 * A rule runs at each element the annotation naming it is written on, or
 * carried on, by an annotation written there that carries it; a rule a type
 * names runs at that type and at every type extending it. The annotation's
 * {@code @Target} says which kinds of element those can be, so a rule
 * narrows the element it is handed to the kinds it judges, and passes any
 * other.
 *
 * <p>
 * A rule is one of two kinds. A {@link Compile compile rule} is about the
 * declaration alone: it runs while a module compiles, where a refusal is a
 * javac error, and again as the registry loads the module, so a module
 * compiled against another SDK meets the same rules. A {@link Runtime runtime
 * rule} needs what only a running tabbie has, such as the loaded class or the
 * registry, and runs when whoever runs it hands that over. A runtime rule may
 * read a compile rule's part; a compile rule never reads a runtime rule's.
 *
 * <p>
 * A rule is a record of what it is handed beside its element, so the walk
 * can build it:
 * <ul>
 * <li>the annotation that named it, typed, as written on the element;</li>
 * <li>another rule's outcome at the same element, with
 * {@link Require @Require} on the component: that rule's part, when it runs
 * only where there is one; an {@code Optional} of it; a {@code List} of the
 * parts several rules declare; or the whole {@link Outcome};</li>
 * <li>for a runtime rule, anything its runner hands over, such as the loaded
 * {@code Class} or the registry.</li>
 * </ul>
 * A rule handed nothing has no components.
 *
 * <p>
 * Where a rule isn't written, it may take the part it has at other elements,
 * as {@link #inheritsFrom(Element)} names them, such as what a method
 * overrides; a rule requiring it then runs wherever it has a part.
 *
 * @param <Part> what it declares, {@code Void} for a rule that only judges
 */
@Ruled({Rule.IsRecord.class, Rule.OneKind.class, Rule.AsksForHandedComponents.class, Rule.AnnotationReadable.class,
    Rule.InheritingHandedNothing.class, Require.WithoutCycle.class, Require.CompileFirst.class,
    Require.PartMatches.class})
public sealed interface Rule<Part> permits Rule.Compile, Rule.Runtime {

  /**
   * Processes an element this rule runs at.
   *
   * @param element the element
   * @return nothing, a part, or a refusal saying what is wrong and how to put
   *         it right
   * @throws IOException when what it reads can't be read
   */
  @NonNull
  Outcome<Part> process(@NonNull Element element) throws IOException;

  /**
   * Names, for an element this rule isn't written at, the elements whose
   * part it takes there: the first of them with one. A rule saying so is
   * built where nothing is written, so it is handed nothing, and reads what
   * it needs from the element.
   *
   * @param element the element
   * @return the elements, in the order it takes the first, empty when it
   *         takes none, as by default
   */
  @NonNull
  default List<Element> inheritsFrom(@NonNull Element element) {
    return List.of();
  }

  /**
   * A rule about the declaration alone, run while a module compiles and again
   * as the registry loads it.
   *
   * @param <Part> what it declares
   */
  non-sealed interface Compile<Part> extends Rule<Part> {

    /**
     * A compile rule that only judges: its part is a refusal of the
     * declaration, or nothing.
     */
    interface Check extends Compile<Void> {

      /**
       * Judges an element this rule runs at.
       *
       * @param element the element
       * @return the refusal, or empty when the element passes
       */
      @NonNull
      Optional<Reason.Declaration> refusal(@NonNull Element element);

      /**
       * {@inheritDoc}
       *
       * @apiNote derived from {@link #refusal(Element)}
       */
      @Override
      default Outcome<Void> process(@NonNull Element element) {
        return refusal(element).<Outcome<Void>>map(Outcome::refused).orElseGet(Outcome::holds);
      }
    }
  }

  /**
   * A rule needing what only a running tabbie has, run when whoever runs it
   * hands that over.
   *
   * @param <Part> what it declares
   */
  non-sealed interface Runtime<Part> extends Rule<Part> {

    /**
     * A runtime rule that only judges: its part is a refusal, or nothing.
     */
    interface Check extends Runtime<Void> {

      /**
       * Judges an element this rule runs at.
       *
       * @param element the element
       * @return the refusal, or empty when the element passes
       * @throws IOException when what it judges can't be read
       */
      @NonNull
      Optional<? extends Reason> refusal(@NonNull Element element) throws IOException;

      /**
       * {@inheritDoc}
       *
       * @apiNote derived from {@link #refusal(Element)}
       */
      @Override
      default Outcome<Void> process(@NonNull Element element) throws IOException {
        return refusal(element).<Outcome<Void>>map(Outcome::refused).orElseGet(Outcome::holds);
      }
    }
  }

  /**
   * A rule is a record of what it is handed, so the walk can build it. The
   * kinds of rule are interfaces, and only those.
   */
  record IsRecord() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type.Class || element instanceof Type.Enum
          ? Optional.of(Reason.Declaration.of(IsRecord.class, element.display(), "%s is a rule, but isn't a record.")
              .withFix(new Fix.Help("Make it a record of what it is handed.")))
          : Optional.empty();
    }
  }

  /**
   * A rule is a compile rule or a runtime rule, never both.
   */
  record OneKind() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      return element instanceof Type.Record type && type.is(Compile.class) && type.is(Runtime.class)
          ? Optional.of(Reason.Declaration.of(OneKind.class, type.display(),
              "%s is a compile rule and a runtime rule.")
              .withFix(new Fix.Help("Keep the kind it is: compile, about the declaration alone, or runtime.")))
          : Optional.empty();
    }
  }

  /**
   * A compile rule is handed only the annotation that named it, each once,
   * and other rules' parts through {@code @Require}: the element comes to
   * {@link Rule#process(Element)}. A runtime rule may ask for anything, since
   * whoever runs it says what it hands.
   */
  record AsksForHandedComponents() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type.Record type) || !type.is(Compile.class)) {
        return Optional.empty();
      }
      Fix fix = new Fix.Help("""
          Ask for the annotation that named it, or another rule's part with @Require; the element comes to \
          process. A rule needing the loaded Class or the Registry is a runtime rule.""");
      List<Component> asked = type.components().stream().filter(component -> !component.has(Require.class)).toList();
      for (Component component : asked) {
        String shown = component.type().type().map(Type::name).orElse(component.type().qualified());
        if (component.type().type().filter(Type.Annotation.class::isInstance).isEmpty()) {
          return Optional.of(Reason.Declaration.of(AsksForHandedComponents.class, type.display(component),
              "%s asks for a %s, which isn't handed over.", shown).withFix(fix));
        }
        if (asked.stream().filter(each -> each.type().qualified().equals(component.type().qualified())).count() > 1) {
          return Optional.of(Reason.Declaration.of(AsksForHandedComponents.class, type.display(component),
              "%s asks for a %s twice.", shown).withFix(fix));
        }
      }
      return Optional.empty();
    }
  }

  /**
   * A compile rule reads its annotation typed only when every element it has
   * can be read so: while compiling, an element holding a class can't be.
   */
  record AnnotationReadable() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type.Record type) || !type.is(Compile.class)) {
        return Optional.empty();
      }
      return type.components().stream()
          .flatMap(component -> component.type().type()
              .filter(Type.Annotation.class::isInstance)
              .filter(annotation -> annotation.methods().stream().anyMatch(each -> holdsClass(each.returns())))
              .map(annotation -> Reason.Declaration.of(AnnotationReadable.class, type.display(component),
                  "%s asks for @%s typed, but while compiling an element holding a class can't be read so.",
                  annotation.name())
                  .withFix(new Fix.Help(String.format("Read @%s from the element, through its Values.",
                      annotation.name()))))
              .stream())
          .findFirst();
    }

    /**
     * Whether an element holds a class, or classes.
     *
     * @param use the element's type
     * @return true when it does
     */
    private static boolean holdsClass(Use use) {
      String erased = use.qualified().replaceAll("<.*>", "");
      return erased.equals(Class.class.getCanonicalName()) || erased.equals(Class[].class.getCanonicalName());
    }
  }

  /**
   * A rule saying where it inherits from is handed nothing: it is built
   * where nothing is written to hand it.
   */
  record InheritingHandedNothing() implements Compile.Check {

    @Override
    public Optional<Reason.Declaration> refusal(@NonNull Element element) {
      if (!(element instanceof Type.Record type)
          || type.methods().stream().noneMatch(method -> method.name().equals("inheritsFrom"))) {
        return Optional.empty();
      }
      return type.components().stream()
          .findFirst()
          .map(component -> Reason.Declaration.of(InheritingHandedNothing.class, type.display(component),
              "%s inherits where it isn't written, so it's built there with nothing to hand it, but asks for a %s.",
              component.type().type().map(Type::name).orElse(component.type().qualified()))
              .withFix(new Fix.Help("Read what it needs from the element.")));
    }
  }
}
