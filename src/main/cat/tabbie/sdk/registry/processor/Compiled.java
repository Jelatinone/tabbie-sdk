package cat.tabbie.sdk.registry.processor;

import java.lang.annotation.Annotation;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;

import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.registry.Declaration;
import cat.tabbie.sdk.shape.Collared;
import cat.tabbie.sdk.shape.Layout;
import lombok.NonNull;

/**
 * A declared type as the compiler sees it, adapted to the SDK's
 * {@link Declaration}: the compiler's model, read by name. Everything past
 * this adapter, the declaration and the rules, is the SDK's, shared with the
 * registry.
 *
 * @param type     the declaration's element
 * @param elements the compiler's utilities for elements
 * @param types    the compiler's utilities for types
 */
record Compiled(@NonNull TypeElement type, @NonNull Elements elements, @NonNull Types types)
    implements Declaration.Type {

  @Override
  public String name() {
    return type.getSimpleName().toString();
  }

  @Override
  public String display() {
    Deque<String> names = new ArrayDeque<>();
    Element each = type;
    while (each instanceof TypeElement current) {
      names.addFirst(current.getSimpleName().toString());
      each = current.getEnclosingElement();
    }
    return String.join(".", names);
  }

  @Override
  public String qualified() {
    return type.getQualifiedName().toString();
  }

  @Override
  public Optional<Declaration.Type> enclosing() {
    return type.getEnclosingElement() instanceof TypeElement outer
        ? Optional.of(new Compiled(outer, elements, types))
        : Optional.empty();
  }

  @Override
  public List<Declaration.Type> supertypes() {
    return types.directSupertypes(type.asType()).stream()
        .filter(each -> each.getKind() == TypeKind.DECLARED)
        .map(each -> (TypeElement) ((DeclaredType) each).asElement())
        .filter(each -> !each.getQualifiedName().contentEquals(Object.class.getCanonicalName()))
        .<Declaration.Type>map(each -> new Compiled(each, elements, types))
        .toList();
  }

  @Override
  public List<Declaration.Type> nested() {
    return type.getEnclosedElements().stream()
        .filter(TypeElement.class::isInstance)
        .<Declaration.Type>map(each -> new Compiled((TypeElement) each, elements, types))
        .toList();
  }

  @Override
  public List<String> annotations() {
    return type.getAnnotationMirrors().stream().map(Compiled::qualified).toList();
  }

  @Override
  public Optional<Declaration.Values> annotation(@NonNull Class<? extends Annotation> annotation) {
    return type.getAnnotationMirrors().stream()
        .filter(each -> qualified(each).equals(annotation.getCanonicalName()))
        .<Declaration.Values>map(each -> new Annotated(each, elements, types))
        .findFirst();
  }

  @Override
  public List<Declaration.Type> annotated() {
    return annotated(type.getAnnotationMirrors(), elements, types);
  }

  @Override
  public List<Declaration.Method> methods() {
    return ElementFilter.methodsIn(type.getEnclosedElements()).stream()
        .filter(method -> elements.getOrigin(method) == Elements.Origin.EXPLICIT)
        .sorted(Comparator.comparing(method -> method.getSimpleName().toString()))
        .<Declaration.Method>map(method -> new Defined(method, elements, types))
        .toList();
  }

  @Override
  public Optional<Declaration.Use> of() {
    return type.getInterfaces().stream()
        .filter(DeclaredType.class::isInstance)
        .map(DeclaredType.class::cast)
        .filter(each -> Layout.Kind.reads(((TypeElement) each.asElement()).getQualifiedName().toString())
            && !each.getTypeArguments().isEmpty())
        .<Declaration.Use>map(each -> new Typed(each.getTypeArguments().getFirst(), elements, types))
        .findFirst();
  }

  @Override
  public List<Declaration.Component> components() {
    return type.getRecordComponents().stream()
        .map(component -> new Declaration.Component(component.getSimpleName().toString(),
            new Typed(component.asType(), elements, types), component.getAnnotationMirrors().stream()
                .filter(mirror -> qualified(mirror).equals(Parameter.class.getCanonicalName()))
                .findFirst()
                .map(mirror -> new Annotated(mirror, elements, types))))
        .toList();
  }

  @Override
  public boolean record() {
    return type.getKind() == ElementKind.RECORD;
  }

  @Override
  public boolean empty() {
    return type.getEnclosedElements().isEmpty();
  }

  /**
   * Reads the types of some annotations.
   *
   * @param mirrors  the annotations, as an element carries them
   * @param elements the compiler's utilities for elements
   * @param types    the compiler's utilities for types
   * @return the annotations' types, in order
   */
  private static List<Declaration.Type> annotated(
      List<? extends AnnotationMirror> mirrors,
      Elements elements,
      Types types) {
    return mirrors.stream()
        .map(mirror -> (TypeElement) mirror.getAnnotationType().asElement())
        .<Declaration.Type>map(element -> new Compiled(element, elements, types))
        .toList();
  }

  /**
   * Names an annotation by its type's canonical name.
   */
  private static String qualified(AnnotationMirror mirror) {
    return ((TypeElement) mirror.getAnnotationType().asElement()).getQualifiedName().toString();
  }

  /**
   * An annotation's values, with defaults: enum constants by name, classes by
   * canonical name.
   *
   * @param mirror   the annotation, as an element carries it
   * @param elements the compiler's utilities for elements
   * @param types    the compiler's utilities for types
   */
  record Annotated(@NonNull AnnotationMirror mirror, @NonNull Elements elements, @NonNull Types types)
      implements Declaration.Values {

    @Override
    public List<String> strings(@NonNull String key) {
      return values(key).stream()
          .map(value -> switch (value) {
            case VariableElement constant -> constant.getSimpleName().toString();
            case DeclaredType declared -> ((TypeElement) declared.asElement()).getQualifiedName().toString();
            default -> String.valueOf(value);
          })
          .toList();
    }

    @Override
    public List<Declaration.Type> types(@NonNull String key) {
      return values(key).stream()
          .filter(DeclaredType.class::isInstance)
          .<Declaration.Type>map(value -> new Compiled((TypeElement) ((DeclaredType) value).asElement(),
              elements, types))
          .toList();
    }

    @Override
    public List<Declaration.Values> annotations(@NonNull String key) {
      return values(key).stream()
          .filter(AnnotationMirror.class::isInstance)
          .<Declaration.Values>map(value -> new Annotated((AnnotationMirror) value, elements, types))
          .toList();
    }

    /**
     * Returns an element's values, one for a single value, in order for an
     * array.
     */
    private List<Object> values(String key) {
      return elements.getElementValuesWithDefaults(mirror).entrySet().stream()
          .filter(entry -> entry.getKey().getSimpleName().contentEquals(key))
          .findFirst()
          .<List<Object>>map(entry -> entry.getValue().getValue() instanceof List<?> list
              ? list.stream().<Object>map(each -> ((AnnotationValue) each).getValue()).toList()
              : List.of(entry.getValue().getValue()))
          .orElse(List.of());
    }
  }

  /**
   * A method written in a declared type.
   *
   * @param method   the method's element
   * @param elements the compiler's utilities for elements
   * @param types    the compiler's utilities for types
   */
  record Defined(@NonNull ExecutableElement method, @NonNull Elements elements, @NonNull Types types)
      implements Declaration.Method {

    @Override
    public String name() {
      return method.getSimpleName().toString();
    }

    @Override
    public List<String> annotations() {
      return method.getAnnotationMirrors().stream().map(Compiled::qualified).toList();
    }

    @Override
    public Optional<Declaration.Values> annotation(@NonNull Class<? extends Annotation> annotation) {
      return method.getAnnotationMirrors().stream()
          .filter(each -> qualified(each).equals(annotation.getCanonicalName()))
          .<Declaration.Values>map(each -> new Annotated(each, elements, types))
          .findFirst();
    }

    @Override
    public List<Declaration.Type> annotated() {
      return Compiled.annotated(method.getAnnotationMirrors(), elements, types);
    }

    @Override
    public Declaration.Use returns() {
      return new Typed(method.getReturnType(), elements, types);
    }

    @Override
    public List<Declaration.Use> arguments() {
      return method.getParameters().stream()
          .<Declaration.Use>map(parameter -> new Typed(parameter.asType(), elements, types))
          .toList();
    }

    @Override
    public boolean defaulted() {
      return method.getModifiers().contains(Modifier.DEFAULT);
    }

    @Override
    public boolean abstracted() {
      return method.getModifiers().contains(Modifier.ABSTRACT);
    }

    @Override
    public boolean exposed() {
      return method.getModifiers().contains(Modifier.PUBLIC);
    }

    @Override
    public boolean instance() {
      return !method.getModifiers().contains(Modifier.STATIC);
    }

    @Override
    public Optional<String> statement() {
      return Optional.ofNullable(elements.getDocComment(method))
          .map(comment -> comment.lines()
              .map(String::strip)
              .takeWhile(line -> !line.startsWith("@"))
              .filter(line -> !line.isEmpty())
              .collect(Collectors.joining(" ")))
          .filter(description -> !description.isEmpty());
    }
  }

  /**
   * A type where it is used, with the annotations written on it.
   *
   * @param use      the type as written
   * @param elements the compiler's utilities for elements
   * @param types    the compiler's utilities for types
   */
  record Typed(@NonNull TypeMirror use, @NonNull Elements elements, @NonNull Types types) implements Declaration.Use {

    @Override
    public String qualified() {
      return use instanceof DeclaredType declared
          ? ((TypeElement) declared.asElement()).getQualifiedName().toString()
          : use.toString();
    }

    @Override
    public Optional<Declaration.Type> type() {
      return use instanceof DeclaredType declared
          ? Optional.of(new Compiled((TypeElement) declared.asElement(), elements, types))
          : Optional.empty();
    }

    @Override
    public boolean collared() {
      return use.getAnnotationMirrors().stream()
          .anyMatch(each -> Compiled.qualified(each).equals(Collared.class.getCanonicalName()));
    }

    @Override
    public List<Declaration.Use> arguments() {
      return use instanceof DeclaredType declared
          ? declared.getTypeArguments().stream()
              .<Declaration.Use>map(each -> new Typed(each, elements, types))
              .toList()
          : List.of();
    }
  }
}
