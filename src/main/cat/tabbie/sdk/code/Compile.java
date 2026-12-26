package cat.tabbie.sdk.code;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.AnnotatedConstruct;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.ModuleElement;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.TypeParameterElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;

import lombok.NonNull;

/**
 * Code as the compiler reads it, while a module compiles: one record for each
 * thing the model has, each reading the compiler's element for it through the
 * compiler's utilities, by name. Only a processor makes one, so the compiler's
 * model is needed only while compiling. Inside the records of types, the
 * kinds' names hide {@code java.lang}'s, which are written in full.
 */
sealed interface Compile permits Compile.OfType, Compile.OfMethod, Compile.OfConstructor, Compile.OfField,
    Compile.OfComponent,
    Compile.OfPackage, Compile.OfModule, Compile.OfUse, Compile.OfVariable, Compile.OfValues {

  /**
   * Reads a type the compiler sees as the kind it is.
   *
   * @param element  the type's element
   * @param elements the compiler's utilities for elements
   * @return the type
   */
  static Type type(@NonNull TypeElement element, @NonNull Elements elements) {
    return switch (element.getKind()) {
      case ANNOTATION_TYPE -> new OfAnnotation(element, elements);
      case INTERFACE -> new OfInterface(element, elements);
      case RECORD -> new OfRecord(element, elements);
      case ENUM -> new OfEnum(element, elements);
      default -> new OfClass(element, elements);
    };
  }

  /**
   * Reads a type where it is used as the kind it is.
   *
   * @param use      the type as written
   * @param elements the compiler's utilities for elements
   * @return the use
   */
  static Use use(@NonNull TypeMirror use, @NonNull Elements elements) {
    return switch (use) {
      case DeclaredType declared -> new OfDeclared(declared, elements);
      case TypeVariable variable -> new OfVariableUse(variable, elements);
      case ArrayType array -> new OfArray(array, elements);
      case WildcardType wildcard -> new OfWildcard(wildcard, elements);
      default -> new OfPrimitive(use, elements);
    };
  }

  /**
   * Reads the modifiers the compiler gives, as the model names them.
   *
   * @param element the element carrying them
   * @return the modifiers, written or implied
   */
  static Set<Modifier> modifiers(javax.lang.model.element.@NonNull Element element) {
    return element.getModifiers().stream()
        .map(each -> Modifier.valueOf(each.name()))
        .collect(Collectors.toUnmodifiableSet());
  }

  /**
   * Reads the annotations written on an element, or on a type where it is
   * used.
   *
   * @param construct what they are written on
   * @param elements  the compiler's utilities for elements
   * @return their values, in the order they are written
   */
  static List<Values> annotations(@NonNull AnnotatedConstruct construct, @NonNull Elements elements) {
    return construct.getAnnotationMirrors().stream()
        .<Values>map(mirror -> new OfValues(mirror, elements, Optional.of(construct)))
        .toList();
  }

  /**
   * A type, as the compiler reads it.
   */
  sealed interface OfType extends Compile, Type permits OfClass, OfRecord, OfInterface, OfAnnotation, OfEnum {

    /**
     * Returns the type's element.
     *
     * @return the element
     */
    TypeElement element();

    /**
     * Returns the compiler's utilities for elements.
     *
     * @return the utilities
     */
    Elements elements();

    @Override
    default Optional<java.lang.Class<?>> reflected() {
      return Optional.empty();
    }

    @Override
    default String name() {
      return element().getSimpleName().toString();
    }

    @Override
    default List<Values> annotations() {
      return Compile.annotations(element(), elements());
    }

    @Override
    default Set<Modifier> modifiers() {
      return Compile.modifiers(element());
    }

    @Override
    default Optional<Element> parent() {
      return switch (element().getEnclosingElement()) {
        case TypeElement outer -> Optional.of(Compile.type(outer, elements()));
        case PackageElement owner -> Optional.of(new OfPackage(owner, elements()));
        default -> Optional.empty();
      };
    }

    @Override
    default String qualified() {
      return element().getQualifiedName().toString();
    }

    @Override
    default String binary() {
      return elements().getBinaryName(element()).toString();
    }

    @Override
    default List<Use.Declared> extended() {
      return Stream.concat(Stream.of(element().getSuperclass()), element().getInterfaces().stream())
          .filter(DeclaredType.class::isInstance)
          .map(DeclaredType.class::cast)
          .filter(each -> !((TypeElement) each.asElement()).getQualifiedName()
              .contentEquals(Object.class.getCanonicalName()))
          .<Use.Declared>map(each -> new OfDeclared(each, elements()))
          .toList();
    }

    @Override
    default List<Variable> variables() {
      return element().getTypeParameters().stream()
          .<Variable>map(each -> new OfVariable(each, elements()))
          .toList();
    }

    @Override
    default List<Type> nested() {
      return ElementFilter.typesIn(element().getEnclosedElements()).stream()
          .map(each -> Compile.type(each, elements()))
          .toList();
    }

    @Override
    default List<Method> methods() {
      return ElementFilter.methodsIn(element().getEnclosedElements()).stream()
          .filter(method -> elements().getOrigin(method) == Elements.Origin.EXPLICIT)
          .sorted(Comparator.comparing(method -> method.getSimpleName().toString()))
          .filter(method -> element().getRecordComponents().stream()
              .noneMatch(component -> method.equals(component.getAccessor())))
          .<Method>map(method -> new OfMethod(method, elements()))
          .toList();
    }

    @Override
    default List<Constructor> constructors() {
      return ElementFilter.constructorsIn(element().getEnclosedElements()).stream()
          .<Constructor>map(constructor -> new OfConstructor(constructor, elements()))
          .toList();
    }

    @Override
    default List<Field> fields() {
      // A record's instance fields are its components, and an enum's constants aren't its fields
      return ElementFilter.fieldsIn(element().getEnclosedElements()).stream()
          .filter(field -> field.getKind() == ElementKind.FIELD)
          .filter(field -> elements().getOrigin(field) == Elements.Origin.EXPLICIT)
          .filter(field -> element().getKind() != ElementKind.RECORD
              || field.getModifiers().contains(javax.lang.model.element.Modifier.STATIC))
          .<Field>map(field -> new OfField(field, elements()))
          .toList();
    }
  }

  /**
   * A class that is none of the other kinds, as the compiler reads it.
   *
   * @param element  the type's element
   * @param elements the compiler's utilities for elements
   */
  record OfClass(@NonNull TypeElement element, @NonNull Elements elements) implements OfType, Type.Class {
  }

  /**
   * A record, as the compiler reads it.
   *
   * @param element  the type's element
   * @param elements the compiler's utilities for elements
   */
  record OfRecord(@NonNull TypeElement element, @NonNull Elements elements) implements OfType, Type.Record {

    @Override
    public List<Component> components() {
      return element.getRecordComponents().stream()
          .<Component>map(component -> new OfComponent(component, elements))
          .toList();
    }
  }

  /**
   * An interface, as the compiler reads it.
   *
   * @param element  the type's element
   * @param elements the compiler's utilities for elements
   */
  record OfInterface(@NonNull TypeElement element, @NonNull Elements elements) implements OfType, Type.Interface {
  }

  /**
   * An annotation, as the compiler reads it.
   *
   * @param element  the type's element
   * @param elements the compiler's utilities for elements
   */
  record OfAnnotation(@NonNull TypeElement element, @NonNull Elements elements) implements OfType, Type.Annotation {
  }

  /**
   * An enum, as the compiler reads it.
   *
   * @param element  the type's element
   * @param elements the compiler's utilities for elements
   */
  record OfEnum(@NonNull TypeElement element, @NonNull Elements elements) implements OfType, Type.Enum {

    @Override
    public List<String> constants() {
      return element.getEnclosedElements().stream()
          .filter(each -> each.getKind() == ElementKind.ENUM_CONSTANT)
          .map(each -> each.getSimpleName().toString())
          .toList();
    }
  }

  /**
   * A method, as the compiler reads it.
   *
   * @param element  the method's element
   * @param elements the compiler's utilities for elements
   */
  record OfMethod(@NonNull ExecutableElement element, @NonNull Elements elements) implements Compile, Method {

    @Override
    public Optional<java.lang.reflect.Method> reflected() {
      return Optional.empty();
    }

    @Override
    public String name() {
      return element.getSimpleName().toString();
    }

    @Override
    public List<Values> annotations() {
      return Compile.annotations(element, elements);
    }

    @Override
    public Set<Modifier> modifiers() {
      return Compile.modifiers(element);
    }

    @Override
    public Optional<Element> parent() {
      return Optional.of(Compile.type((TypeElement) element.getEnclosingElement(), elements));
    }

    @Override
    public Use returns() {
      return Compile.use(element.getReturnType(), elements);
    }

    @Override
    public List<Use> arguments() {
      return element.getParameters().stream().map(each -> Compile.use(each.asType(), elements)).toList();
    }
  }

  /**
   * A constructor, as the compiler reads it.
   *
   * @param element  the constructor's element
   * @param elements the compiler's utilities for elements
   */
  record OfConstructor(@NonNull ExecutableElement element, @NonNull Elements elements)
      implements Compile, Constructor {

    @Override
    public String name() {
      return element.getEnclosingElement().getSimpleName().toString();
    }

    @Override
    public List<Values> annotations() {
      return Compile.annotations(element, elements);
    }

    @Override
    public Set<Modifier> modifiers() {
      return Compile.modifiers(element);
    }

    @Override
    public Optional<Element> parent() {
      return Optional.of(Compile.type((TypeElement) element.getEnclosingElement(), elements));
    }

    @Override
    public List<Use> arguments() {
      return element.getParameters().stream().map(each -> Compile.use(each.asType(), elements)).toList();
    }
  }

  /**
   * A field, as the compiler reads it.
   *
   * @param element  the field's element
   * @param elements the compiler's utilities for elements
   */
  record OfField(@NonNull VariableElement element, @NonNull Elements elements) implements Compile, Field {

    @Override
    public String name() {
      return element.getSimpleName().toString();
    }

    @Override
    public List<Values> annotations() {
      return Compile.annotations(element, elements);
    }

    @Override
    public Set<Modifier> modifiers() {
      return Compile.modifiers(element);
    }

    @Override
    public Optional<Element> parent() {
      return Optional.of(Compile.type((TypeElement) element.getEnclosingElement(), elements));
    }

    @Override
    public Use type() {
      return Compile.use(element.asType(), elements);
    }
  }

  /**
   * A record's component, as the compiler reads it.
   *
   * @param element  the component's element
   * @param elements the compiler's utilities for elements
   */
  record OfComponent(@NonNull RecordComponentElement element, @NonNull Elements elements)
      implements Compile, Component {

    @Override
    public Optional<java.lang.reflect.RecordComponent> reflected() {
      return Optional.empty();
    }

    @Override
    public String name() {
      return element.getSimpleName().toString();
    }

    @Override
    public List<Values> annotations() {
      return Compile.annotations(element, elements);
    }

    @Override
    public Set<Modifier> modifiers() {
      return Set.of();
    }

    @Override
    public Optional<Element> parent() {
      return Optional.of(Compile.type((TypeElement) element.getEnclosingElement(), elements));
    }

    @Override
    public Use type() {
      return Compile.use(element.asType(), elements);
    }
  }

  /**
   * A package, as the compiler reads it.
   *
   * @param element  the package's element
   * @param elements the compiler's utilities for elements
   */
  record OfPackage(@NonNull PackageElement element, @NonNull Elements elements) implements Compile, Package {

    @Override
    public String name() {
      return element.getQualifiedName().toString();
    }

    @Override
    public List<Values> annotations() {
      return Compile.annotations(element, elements);
    }

    @Override
    public Set<Modifier> modifiers() {
      return Set.of();
    }

    @Override
    public Optional<Element> parent() {
      return Optional.ofNullable(elements.getModuleOf(element)).map(module -> new OfModule(module, elements));
    }
  }

  /**
   * A module, as the compiler reads it.
   *
   * @param element  the module's element
   * @param elements the compiler's utilities for elements
   */
  record OfModule(@NonNull ModuleElement element, @NonNull Elements elements) implements Compile, Module {

    @Override
    public String name() {
      return element.getQualifiedName().toString();
    }

    @Override
    public List<Values> annotations() {
      return Compile.annotations(element, elements);
    }

    @Override
    public Set<Modifier> modifiers() {
      return Set.of();
    }

    @Override
    public Optional<Element> parent() {
      return Optional.empty();
    }
  }

  /**
   * A type where it is used, as the compiler reads it.
   */
  sealed interface OfUse extends Compile, Use permits OfDeclared, OfVariableUse, OfPrimitive, OfArray, OfWildcard {

    /**
     * Returns the type as written.
     *
     * @return the type
     */
    TypeMirror use();

    /**
     * Returns the compiler's utilities for elements.
     *
     * @return the utilities
     */
    Elements elements();

    @Override
    default List<Values> annotations() {
      return Compile.annotations(use(), elements());
    }
  }

  /**
   * A declared type where it is used, as the compiler reads it.
   *
   * @param use      the type as written
   * @param elements the compiler's utilities for elements
   */
  record OfDeclared(@NonNull DeclaredType use, @NonNull Elements elements) implements OfUse, Use.Declared {

    @Override
    public String qualified() {
      return ((TypeElement) use.asElement()).getQualifiedName().toString();
    }

    @Override
    public Type type() {
      return Compile.type((TypeElement) use.asElement(), elements);
    }

    @Override
    public List<Use> arguments() {
      return use.getTypeArguments().stream().map(each -> Compile.use(each, elements)).toList();
    }
  }

  /**
   * A type variable where it is used, as the compiler reads it.
   *
   * @param use      the variable as written
   * @param elements the compiler's utilities for elements
   */
  record OfVariableUse(@NonNull TypeVariable use, @NonNull Elements elements) implements OfUse, Use.Variable {

    @Override
    public String qualified() {
      return use.asElement().getSimpleName().toString();
    }

    @Override
    public cat.tabbie.sdk.code.Variable variable() {
      return new OfVariable((TypeParameterElement) use.asElement(), elements);
    }
  }

  /**
   * A primitive, or {@code void}, where it is used, as the compiler reads it.
   *
   * @param use      the type as written
   * @param elements the compiler's utilities for elements
   */
  record OfPrimitive(@NonNull TypeMirror use, @NonNull Elements elements) implements OfUse, Use.Primitive {

    @Override
    public String qualified() {
      return use.getKind().name().toLowerCase(Locale.ROOT);
    }
  }

  /**
   * An array where it is used, as the compiler reads it.
   *
   * @param use      the array as written
   * @param elements the compiler's utilities for elements
   */
  record OfArray(@NonNull ArrayType use, @NonNull Elements elements) implements OfUse, Use.Array {

    @Override
    public String qualified() {
      return String.format("%s[]", component().qualified());
    }

    @Override
    public Use component() {
      return Compile.use(use.getComponentType(), elements);
    }
  }

  /**
   * A wildcard type argument, as the compiler reads it.
   *
   * @param use      the wildcard as written
   * @param elements the compiler's utilities for elements
   */
  record OfWildcard(@NonNull WildcardType use, @NonNull Elements elements) implements OfUse, Use.Wildcard {

    @Override
    public String qualified() {
      if (use.getExtendsBound() != null) {
        return String.format("? extends %s", Compile.use(use.getExtendsBound(), elements).qualified());
      }
      return use.getSuperBound() != null
          ? String.format("? super %s", Compile.use(use.getSuperBound(), elements).qualified())
          : "?";
    }
  }

  /**
   * A type variable, as the compiler reads it.
   *
   * @param element  the variable's element, which a type declares
   * @param elements the compiler's utilities for elements
   */
  record OfVariable(@NonNull TypeParameterElement element, @NonNull Elements elements) implements Compile, Variable {

    @Override
    public String name() {
      return element.getSimpleName().toString();
    }

    @Override
    public Element declaring() {
      return switch (element.getGenericElement()) {
        case TypeElement type -> Compile.type(type, elements);
        case ExecutableElement executable when executable.getKind() == ElementKind.CONSTRUCTOR ->
            new OfConstructor(executable, elements);
        case ExecutableElement executable -> new OfMethod(executable, elements);
        default -> throw new IllegalStateException(String.format("%s is declared by %s, which declares no variables.",
            element.getSimpleName(), element.getGenericElement()));
      };
    }

    @Override
    public List<Values> annotations() {
      return Compile.annotations(element, elements);
    }
  }

  /**
   * An annotation's values, with defaults, as the compiler reads them.
   *
   * @param mirror   the annotation, as an element carries it
   * @param elements the compiler's utilities for elements
   * @param on       what it is written on, empty for one inside another's
   *                 value
   */
  record OfValues(@NonNull AnnotationMirror mirror, @NonNull Elements elements,
      @NonNull Optional<AnnotatedConstruct> on) implements Compile, Values {

    @Override
    public Type.Annotation type() {
      return (Type.Annotation) Compile.type((TypeElement) mirror.getAnnotationType().asElement(), elements);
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
    public List<Type> types(@NonNull String key) {
      return values(key).stream()
          .filter(DeclaredType.class::isInstance)
          .map(value -> Compile.type((TypeElement) ((DeclaredType) value).asElement(), elements))
          .toList();
    }

    @Override
    public List<Values> annotations(@NonNull String key) {
      return values(key).stream()
          .filter(AnnotationMirror.class::isInstance)
          .<Values>map(value -> new OfValues((AnnotationMirror) value, elements, Optional.empty()))
          .toList();
    }

    @Override
    public <Written extends java.lang.annotation.Annotation> Written as(
        java.lang.@NonNull Class<Written> written) {
      if (!type().isExactly(written)) {
        throw new IllegalArgumentException(String.format("@%s is read as @%s, which it isn't.", type().name(),
            written.getSimpleName()));
      }
      return on.map(construct -> construct.getAnnotation(written))
          .orElseThrow(() -> new IllegalStateException(String.format(
              "@%s is inside another annotation's value, so the compiler can't read it as itself.",
              written.getSimpleName())));
    }

    /**
     * Returns an element's values, one for a single value, in order for an
     * array.
     *
     * @param key the element's name
     * @return the values, empty when the annotation has no such element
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
}
