package cat.tabbie.sdk.registry.processor;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.AnnotatedConstruct;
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

import cat.tabbie.sdk.registry.Declaration;
import lombok.NonNull;

/**
 * A declared type as the compiler sees it, adapted to the SDK's
 * {@link Declaration}: the compiler's model, read by name. Everything past
 * this adapter, the declaration and the rules, is the SDK's, shared with the
 * registry.
 *
 * @param type  the declaration's element
 * @param model the compiler's model it is read through
 */
record Compiled(@NonNull TypeElement type, @NonNull Model model) implements Declaration.Type {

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
        ? Optional.of(model.type(outer))
        : Optional.empty();
  }

  @Override
  public List<Declaration.Use> extended() {
    return Stream.concat(Stream.of(type.getSuperclass()), type.getInterfaces().stream())
        .filter(each -> each.getKind() == TypeKind.DECLARED)
        .filter(each -> !((TypeElement) ((DeclaredType) each).asElement()).getQualifiedName()
            .contentEquals(Object.class.getCanonicalName()))
        .map(model::use)
        .toList();
  }

  @Override
  public List<Declaration.Type> nested() {
    return ElementFilter.typesIn(type.getEnclosedElements()).stream().map(model::type).toList();
  }

  @Override
  public List<Declaration.Values> annotations() {
    return model.annotations(type);
  }

  @Override
  public List<Declaration.Method> methods() {
    return ElementFilter.methodsIn(type.getEnclosedElements()).stream()
        .filter(method -> model.elements().getOrigin(method) == Elements.Origin.EXPLICIT)
        .sorted(Comparator.comparing(method -> method.getSimpleName().toString()))
        .map(model::method)
        .toList();
  }

  @Override
  public List<Declaration.Component> components() {
    return type.getRecordComponents().stream()
        .map(component -> new Declaration.Component(component.getSimpleName().toString(),
            model.use(component.asType()), model.annotations(component)))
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
   * The compiler's model, which every part of a declaration is read through:
   * its utilities for elements, and the adapters made with them.
   *
   * @param elements the compiler's utilities for elements
   */
  record Model(@NonNull Elements elements) {

    /**
     * Reads a type.
     *
     * @param element the type's element
     * @return the type, as a reader sees it
     */
    Declaration.Type type(@NonNull TypeElement element) {
      return new Compiled(element, this);
    }

    /**
     * Reads a method.
     *
     * @param method the method's element
     * @return the method, as a reader sees it
     */
    Declaration.Method method(@NonNull ExecutableElement method) {
      return new Defined(method, this);
    }

    /**
     * Reads a type where it is used.
     *
     * @param use the type as written
     * @return the use, as a reader sees it
     */
    Declaration.Use use(@NonNull TypeMirror use) {
      return new Typed(use, this);
    }

    /**
     * Reads the annotations written on an element, or on a type where it is
     * used.
     *
     * @param construct what they are written on
     * @return their values, in the order they are written
     */
    List<Declaration.Values> annotations(@NonNull AnnotatedConstruct construct) {
      return construct.getAnnotationMirrors().stream()
          .<Declaration.Values>map(mirror -> new Mirrored(mirror, this))
          .toList();
    }
  }

  /**
   * An annotation's values, with defaults: enum constants by name, classes by
   * canonical name.
   *
   * @param mirror the annotation, as an element carries it
   * @param model  the compiler's model it is read through
   */
  record Mirrored(@NonNull AnnotationMirror mirror, @NonNull Model model) implements Declaration.Values {

    @Override
    public Declaration.Type type() {
      return model.type((TypeElement) mirror.getAnnotationType().asElement());
    }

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
          .map(value -> model.type((TypeElement) ((DeclaredType) value).asElement()))
          .toList();
    }

    @Override
    public List<Declaration.Values> annotations(@NonNull String key) {
      return values(key).stream()
          .filter(AnnotationMirror.class::isInstance)
          .<Declaration.Values>map(value -> new Mirrored((AnnotationMirror) value, model))
          .toList();
    }

    /**
     * Returns an element's values, one for a single value, in order for an
     * array.
     *
     * @param key the element's name
     * @return the values, empty when the annotation has no such element
     */
    private List<Object> values(String key) {
      return model.elements().getElementValuesWithDefaults(mirror).entrySet().stream()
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
   * @param method the method's element
   * @param model  the compiler's model it is read through
   */
  record Defined(@NonNull ExecutableElement method, @NonNull Model model) implements Declaration.Method {

    @Override
    public String name() {
      return method.getSimpleName().toString();
    }

    @Override
    public List<Declaration.Values> annotations() {
      return model.annotations(method);
    }

    @Override
    public Declaration.Use returns() {
      return model.use(method.getReturnType());
    }

    @Override
    public List<Declaration.Use> arguments() {
      return method.getParameters().stream().map(parameter -> model.use(parameter.asType())).toList();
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
      return Optional.ofNullable(model.elements().getDocComment(method))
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
   * @param use   the type as written
   * @param model the compiler's model it is read through
   */
  record Typed(@NonNull TypeMirror use, @NonNull Model model) implements Declaration.Use {

    @Override
    public String qualified() {
      return use instanceof DeclaredType declared
          ? ((TypeElement) declared.asElement()).getQualifiedName().toString()
          : use.toString();
    }

    @Override
    public Optional<Declaration.Type> type() {
      return use instanceof DeclaredType declared
          ? Optional.of(model.type((TypeElement) declared.asElement()))
          : Optional.empty();
    }

    @Override
    public List<Declaration.Values> annotations() {
      return model.annotations(use);
    }

    @Override
    public List<Declaration.Use> arguments() {
      return use instanceof DeclaredType declared
          ? declared.getTypeArguments().stream().map(model::use).toList()
          : List.of();
    }
  }
}
