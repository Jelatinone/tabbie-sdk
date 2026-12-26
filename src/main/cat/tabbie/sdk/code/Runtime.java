package cat.tabbie.sdk.code;

import java.lang.reflect.AccessFlag;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedTypeVariable;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import lombok.NonNull;

/**
 * Code as reflection reads it, once a module loads: one record for each thing
 * the model has, each reading what reflection gives for it, by name. Inside
 * the records of types, the kinds' names hide {@code java.lang}'s, which are
 * written in full.
 */
sealed interface Runtime permits Runtime.OfType, Runtime.OfMethod, Runtime.OfConstructor, Runtime.OfField,
    Runtime.OfComponent,
    Runtime.OfPackage, Runtime.OfModule, Runtime.OfUse, Runtime.OfVariable, Runtime.OfValues {

  /**
   * Reads a loaded type as the kind it is.
   *
   * @param loaded the type, as loaded
   * @return the type
   */
  static Type type(@NonNull java.lang.Class<?> loaded) {
    if (loaded.isAnnotation()) {
      return new OfAnnotation(loaded);
    }
    if (loaded.isInterface()) {
      return new OfInterface(loaded);
    }
    if (loaded.isRecord()) {
      return new OfRecord(loaded);
    }
    if (loaded.isEnum()) {
      return new OfEnum(loaded);
    }
    return new OfClass(loaded);
  }

  /**
   * Reads a type where it is used as the kind it is.
   *
   * @param use the type as written
   * @return the use
   */
  static Use use(@NonNull AnnotatedType use) {
    return switch (use) {
      case AnnotatedArrayType array -> new OfArray(array);
      case AnnotatedTypeVariable variable -> new OfVariableUse(variable);
      case AnnotatedWildcardType wildcard -> new OfWildcard(wildcard);
      default -> use.getType() instanceof java.lang.Class<?> named && named.isPrimitive()
          ? new OfPrimitive(use)
          : new OfDeclared(use);
    };
  }

  /**
   * Reads the flags reflection gives that are modifiers in source, as the
   * model names them. What reflection says beside its flags, such as a
   * method being a default, each reader adds.
   *
   * @param flags the flags reflection gives
   * @return the modifiers among them
   */
  static Set<Modifier> modifiers(@NonNull Set<AccessFlag> flags) {
    return flags.stream()
        .filter(AccessFlag::sourceModifier)
        .map(flag -> flag == AccessFlag.STRICT ? Modifier.STRICTFP : Modifier.valueOf(flag.name()))
        .collect(Collectors.toUnmodifiableSet());
  }

  /**
   * A type, as reflection reads it.
   */
  sealed interface OfType extends Runtime, Type permits OfClass, OfRecord, OfInterface, OfAnnotation, OfEnum {

    /**
     * Returns the type, as loaded.
     *
     * @return the type
     */
    java.lang.Class<?> loaded();

    @Override
    default Optional<java.lang.Class<?>> reflected() {
      return Optional.of(loaded());
    }

    @Override
    default String name() {
      return loaded().getSimpleName();
    }

    @Override
    default List<Values> annotations() {
      return OfValues.on(loaded());
    }

    @Override
    default Set<Modifier> modifiers() {
      Set<Modifier> modifiers = EnumSet.noneOf(Modifier.class);
      modifiers.addAll(Runtime.modifiers(loaded().accessFlags()));
      boolean extendsSealed = Stream.concat(Stream.ofNullable(loaded().getSuperclass()),
          Arrays.stream(loaded().getInterfaces())).anyMatch(java.lang.Class::isSealed);
      if (loaded().isSealed()) {
        modifiers.add(Modifier.SEALED);
      } else if (extendsSealed && !modifiers.contains(Modifier.FINAL)) {
        modifiers.add(Modifier.NON_SEALED);
      }
      return Collections.unmodifiableSet(modifiers);
    }

    @Override
    default Optional<Element> parent() {
      java.lang.Class<?> outer = loaded().getEnclosingClass();
      return outer != null
          ? Optional.of(Runtime.type(outer))
          : Optional.of(new OfPackage(loaded().getPackage(), loaded().getModule()));
    }

    @Override
    default String qualified() {
      return loaded().getName().replace('$', '.');
    }

    @Override
    default String binary() {
      return loaded().getName();
    }

    @Override
    default List<Use.Declared> extended() {
      return Stream.concat(Stream.ofNullable(loaded().getAnnotatedSuperclass()),
          Arrays.stream(loaded().getAnnotatedInterfaces()))
          .filter(each -> each.getType() != Object.class)
          .<Use.Declared>map(OfDeclared::new)
          .toList();
    }

    @Override
    default List<Variable> variables() {
      return Arrays.stream(loaded().getTypeParameters()).<Variable>map(OfVariable::new).toList();
    }

    @Override
    default List<Type> nested() {
      return Arrays.stream(loaded().getDeclaredClasses()).map(Runtime::type).toList();
    }

    @Override
    default List<Method> methods() {
      return Arrays.stream(loaded().getDeclaredMethods())
          .filter(method -> !method.isSynthetic() && !method.isBridge())
          .sorted(Comparator.comparing(java.lang.reflect.Method::getName))
          .filter(method -> Stream.ofNullable(loaded().getRecordComponents())
              .flatMap(Arrays::stream)
              .noneMatch(component -> method.equals(component.getAccessor())))
          .<Method>map(OfMethod::new)
          .toList();
    }

    @Override
    default List<Constructor> constructors() {
      return Arrays.stream(loaded().getDeclaredConstructors()).<Constructor>map(OfConstructor::new).toList();
    }

    @Override
    default List<Field> fields() {
      // A record's instance fields are its components, and an enum's constants aren't its fields
      return Arrays.stream(loaded().getDeclaredFields())
          .filter(field -> !field.isSynthetic() && !field.isEnumConstant())
          .filter(field -> !loaded().isRecord() || field.accessFlags().contains(AccessFlag.STATIC))
          .<Field>map(OfField::new)
          .toList();
    }
  }

  /**
   * A class that is none of the other kinds, as reflection reads it.
   *
   * @param loaded the type, as loaded
   */
  record OfClass(@NonNull java.lang.Class<?> loaded) implements OfType, Type.Class {
  }

  /**
   * A record, as reflection reads it.
   *
   * @param loaded the type, as loaded
   */
  record OfRecord(@NonNull java.lang.Class<?> loaded) implements OfType, Type.Record {

    @Override
    public List<Component> components() {
      return Arrays.stream(loaded.getRecordComponents()).<Component>map(OfComponent::new).toList();
    }
  }

  /**
   * An interface, as reflection reads it.
   *
   * @param loaded the type, as loaded
   */
  record OfInterface(@NonNull java.lang.Class<?> loaded) implements OfType, Type.Interface {
  }

  /**
   * An annotation, as reflection reads it.
   *
   * @param loaded the type, as loaded
   */
  record OfAnnotation(@NonNull java.lang.Class<?> loaded) implements OfType, Type.Annotation {
  }

  /**
   * An enum, as reflection reads it.
   *
   * @param loaded the type, as loaded
   */
  record OfEnum(@NonNull java.lang.Class<?> loaded) implements OfType, Type.Enum {

    @Override
    public List<String> constants() {
      return Arrays.stream(loaded.getDeclaredFields())
          .filter(java.lang.reflect.Field::isEnumConstant)
          .map(java.lang.reflect.Field::getName)
          .toList();
    }
  }

  /**
   * A method, as reflection reads it.
   *
   * @param loaded the method, as loaded
   */
  record OfMethod(java.lang.reflect.@NonNull Method loaded) implements Runtime, Method {

    @Override
    public Optional<java.lang.reflect.Method> reflected() {
      return Optional.of(loaded);
    }

    @Override
    public String name() {
      return loaded.getName();
    }

    @Override
    public List<Values> annotations() {
      return OfValues.on(loaded);
    }

    @Override
    public Set<Modifier> modifiers() {
      Set<Modifier> modifiers = EnumSet.noneOf(Modifier.class);
      modifiers.addAll(Runtime.modifiers(loaded.accessFlags()));
      if (loaded.isDefault()) {
        modifiers.add(Modifier.DEFAULT);
      }
      return Collections.unmodifiableSet(modifiers);
    }

    @Override
    public Optional<Element> parent() {
      return Optional.of(Runtime.type(loaded.getDeclaringClass()));
    }

    @Override
    public Use returns() {
      return Runtime.use(loaded.getAnnotatedReturnType());
    }

    @Override
    public List<Use> arguments() {
      return Arrays.stream(loaded.getAnnotatedParameterTypes()).map(Runtime::use).toList();
    }
  }

  /**
   * A constructor, as reflection reads it.
   *
   * @param loaded the constructor
   */
  record OfConstructor(java.lang.reflect.@NonNull Constructor<?> loaded) implements Runtime, Constructor {

    @Override
    public String name() {
      return loaded.getDeclaringClass().getSimpleName();
    }

    @Override
    public List<Values> annotations() {
      return OfValues.on(loaded);
    }

    @Override
    public Set<Modifier> modifiers() {
      return Runtime.modifiers(loaded.accessFlags());
    }

    @Override
    public Optional<Element> parent() {
      return Optional.of(Runtime.type(loaded.getDeclaringClass()));
    }

    @Override
    public List<Use> arguments() {
      return Arrays.stream(loaded.getAnnotatedParameterTypes()).map(Runtime::use).toList();
    }
  }

  /**
   * A field, as reflection reads it.
   *
   * @param loaded the field
   */
  record OfField(java.lang.reflect.@NonNull Field loaded) implements Runtime, Field {

    @Override
    public String name() {
      return loaded.getName();
    }

    @Override
    public List<Values> annotations() {
      return OfValues.on(loaded);
    }

    @Override
    public Set<Modifier> modifiers() {
      return Runtime.modifiers(loaded.accessFlags());
    }

    @Override
    public Optional<Element> parent() {
      return Optional.of(Runtime.type(loaded.getDeclaringClass()));
    }

    @Override
    public Use type() {
      return Runtime.use(loaded.getAnnotatedType());
    }
  }

  /**
   * A record's component, as reflection reads it. Reflection makes a new
   * component each time it is asked, so two are the same by the accessor they
   * share.
   *
   * @param loaded the component
   */
  record OfComponent(@NonNull RecordComponent loaded) implements Runtime, Component {

    @Override
    public Optional<RecordComponent> reflected() {
      return Optional.of(loaded);
    }

    @Override
    public String name() {
      return loaded.getName();
    }

    @Override
    public List<Values> annotations() {
      return OfValues.on(loaded);
    }

    @Override
    public Set<Modifier> modifiers() {
      return Set.of();
    }

    @Override
    public Optional<Element> parent() {
      return Optional.of(Runtime.type(loaded.getDeclaringRecord()));
    }

    @Override
    public Use type() {
      return Runtime.use(loaded.getAnnotatedType());
    }

    @Override
    public boolean equals(Object other) {
      return other instanceof OfComponent component && loaded.getAccessor().equals(component.loaded.getAccessor());
    }

    @Override
    public int hashCode() {
      return loaded.getAccessor().hashCode();
    }
  }

  /**
   * A package, as reflection reads it.
   *
   * @param loaded the package
   * @param module the module it is in
   */
  record OfPackage(java.lang.@NonNull Package loaded, java.lang.@NonNull Module module) implements Runtime, Package {

    @Override
    public String name() {
      return loaded.getName();
    }

    @Override
    public List<Values> annotations() {
      return OfValues.on(loaded);
    }

    @Override
    public Set<Modifier> modifiers() {
      return Set.of();
    }

    @Override
    public Optional<Element> parent() {
      return Optional.of(new OfModule(module));
    }
  }

  /**
   * A module, as reflection reads it.
   *
   * @param loaded the module
   */
  record OfModule(java.lang.@NonNull Module loaded) implements Runtime, Module {

    @Override
    public String name() {
      return Optional.ofNullable(loaded.getName()).orElse("");
    }

    @Override
    public List<Values> annotations() {
      return OfValues.on(loaded);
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
   * A type where it is used, as reflection reads it.
   */
  sealed interface OfUse extends Runtime, Use permits OfDeclared, OfVariableUse, OfPrimitive, OfArray, OfWildcard {

    /**
     * Returns the type as written.
     *
     * @return the type
     */
    AnnotatedType use();

    @Override
    default List<Values> annotations() {
      return OfValues.on(use());
    }
  }

  /**
   * A declared type where it is used, as reflection reads it.
   *
   * @param use the type as written
   */
  record OfDeclared(@NonNull AnnotatedType use) implements OfUse, Use.Declared {

    @Override
    public String qualified() {
      return raw().getCanonicalName();
    }

    @Override
    public Type type() {
      return Runtime.type(raw());
    }

    @Override
    public List<Use> arguments() {
      return use instanceof AnnotatedParameterizedType parameterized
          ? Arrays.stream(parameterized.getAnnotatedActualTypeArguments()).map(Runtime::use).toList()
          : List.of();
    }

    /**
     * Returns the class it names, without its type arguments.
     *
     * @return the class
     */
    private java.lang.Class<?> raw() {
      return use.getType() instanceof ParameterizedType parameterized
          ? (java.lang.Class<?>) parameterized.getRawType()
          : (java.lang.Class<?>) use.getType();
    }
  }

  /**
   * A type variable where it is used, as reflection reads it.
   *
   * @param use the variable as written
   */
  record OfVariableUse(@NonNull AnnotatedTypeVariable use) implements OfUse, Use.Variable {

    @Override
    public String qualified() {
      return use.getType().getTypeName();
    }

    @Override
    public cat.tabbie.sdk.code.Variable variable() {
      return new OfVariable((java.lang.reflect.TypeVariable<?>) use.getType());
    }
  }

  /**
   * A primitive, or {@code void}, where it is used, as reflection reads it.
   *
   * @param use the type as written
   */
  record OfPrimitive(@NonNull AnnotatedType use) implements OfUse, Use.Primitive {

    @Override
    public String qualified() {
      return use.getType().getTypeName();
    }
  }

  /**
   * An array where it is used, as reflection reads it.
   *
   * @param use the array as written
   */
  record OfArray(@NonNull AnnotatedArrayType use) implements OfUse, Use.Array {

    @Override
    public String qualified() {
      return String.format("%s[]", component().qualified());
    }

    @Override
    public Use component() {
      return Runtime.use(use.getAnnotatedGenericComponentType());
    }
  }

  /**
   * A wildcard type argument, as reflection reads it.
   *
   * @param use the wildcard as written
   */
  record OfWildcard(@NonNull AnnotatedWildcardType use) implements OfUse, Use.Wildcard {

    @Override
    public String qualified() {
      if (use.getAnnotatedLowerBounds().length > 0) {
        return String.format("? super %s", Runtime.use(use.getAnnotatedLowerBounds()[0]).qualified());
      }
      return Arrays.stream(use.getAnnotatedUpperBounds())
          .filter(bound -> bound.getType() != Object.class)
          .findFirst()
          .map(bound -> String.format("? extends %s", Runtime.use(bound).qualified()))
          .orElse("?");
    }
  }

  /**
   * A type variable, as reflection reads it.
   *
   * @param loaded the variable, which a type declares
   */
  record OfVariable(java.lang.reflect.@NonNull TypeVariable<?> loaded) implements Runtime, Variable {

    @Override
    public String name() {
      return loaded.getName();
    }

    @Override
    public Element declaring() {
      return switch (loaded.getGenericDeclaration()) {
        case java.lang.Class<?> type -> Runtime.type(type);
        case java.lang.reflect.Method method -> new OfMethod(method);
        case java.lang.reflect.Constructor<?> constructor -> new OfConstructor(constructor);
        default -> throw new IllegalStateException(String.format("%s is declared by %s, which declares no variables.",
            loaded.getName(), loaded.getGenericDeclaration()));
      };
    }

    @Override
    public List<Values> annotations() {
      return OfValues.on(loaded);
    }
  }

  /**
   * An annotation's values, as reflection reads them through its elements.
   *
   * @param annotation the annotation
   */
  record OfValues(java.lang.annotation.@NonNull Annotation annotation) implements Runtime, Values {

    /**
     * Reads the annotations written on something reflection sees.
     *
     * @param element what they are written on
     * @return their values, in the order they are written
     */
    static List<Values> on(@NonNull AnnotatedElement element) {
      return Arrays.stream(element.getDeclaredAnnotations()).<Values>map(OfValues::new).toList();
    }

    @Override
    public Type.Annotation type() {
      return (Type.Annotation) Runtime.type(annotation.annotationType());
    }

    @Override
    public List<String> strings(@NonNull String key) {
      return values(key).stream()
          .map(value -> switch (value) {
            case java.lang.Enum<?> constant -> constant.name();
            case java.lang.Class<?> named -> named.getCanonicalName();
            default -> String.valueOf(value);
          })
          .toList();
    }

    @Override
    public List<Type> types(@NonNull String key) {
      return values(key).stream()
          .filter(java.lang.Class.class::isInstance)
          .map(value -> Runtime.type((java.lang.Class<?>) value))
          .toList();
    }

    @Override
    public List<Values> annotations(@NonNull String key) {
      return values(key).stream()
          .filter(java.lang.annotation.Annotation.class::isInstance)
          .<Values>map(value -> new OfValues((java.lang.annotation.Annotation) value))
          .toList();
    }

    @Override
    public <Written extends java.lang.annotation.Annotation> Written as(
        java.lang.@NonNull Class<Written> written) {
      if (!written.isInstance(annotation)) {
        throw new IllegalArgumentException(String.format("@%s is read as @%s, which it isn't.",
            annotation.annotationType().getSimpleName(), written.getSimpleName()));
      }
      return written.cast(annotation);
    }

    /**
     * Returns an element's values, one for a single value, in order for an
     * array.
     *
     * @param key the element's name
     * @return the values, empty when the annotation has no such element
     * @throws Violation with {@link Reason.Registry.Unreachable} when the
     *                   element can't be read
     */
    private List<Object> values(String key) {
      Object value;
      try {
        value = annotation.annotationType().getMethod(key).invoke(annotation);
      } catch (NoSuchMethodException exception) {
        return List.of();
      } catch (IllegalAccessException | InvocationTargetException exception) {
        throw new Violation(new Reason.Registry.Unreachable(String.format("@%s(%s)",
            annotation.annotationType().getName(), key)), exception);
      }
      if (value.getClass().isArray()) {
        Object array = value;
        return IntStream.range(0, Array.getLength(array)).mapToObj(index -> Array.get(array, index)).toList();
      }
      return List.of(value);
    }
  }
}
