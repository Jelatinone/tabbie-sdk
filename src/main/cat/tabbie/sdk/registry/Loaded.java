package cat.tabbie.sdk.registry;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.shape.Collared;
import cat.tabbie.sdk.shape.Layout;
import lombok.NonNull;

/**
 * A declared type as the registry loads it, adapted to the SDK's
 * {@link Declaration}: reflection, read by name. Everything past this
 * adapter, the declaration and the rules, is the SDK's, shared with the
 * processor.
 *
 * @param type the declaration's class
 */
record Loaded(@NonNull Class<?> type) implements Declaration.Type {

  @Override
  public String name() {
    return type.getSimpleName();
  }

  @Override
  public String display() {
    String name = type.getName();
    return (type.getPackageName().isEmpty() ? name : name.substring(type.getPackageName().length() + 1))
        .replace('$', '.');
  }

  @Override
  public String qualified() {
    return type.getName().replace('$', '.');
  }

  @Override
  public Optional<Declaration.Type> enclosing() {
    return Optional.ofNullable(type.getEnclosingClass()).map(Loaded::new);
  }

  @Override
  public List<Declaration.Type> supertypes() {
    List<Declaration.Type> all = new ArrayList<>();
    if (type.getSuperclass() != null && type.getSuperclass() != Object.class) {
      all.add(new Loaded(type.getSuperclass()));
    }
    Arrays.stream(type.getInterfaces()).map(Loaded::new).forEach(all::add);
    return List.copyOf(all);
  }

  @Override
  public List<Declaration.Type> nested() {
    return Arrays.stream(type.getDeclaredClasses()).<Declaration.Type>map(Loaded::new).toList();
  }

  @Override
  public List<String> annotations() {
    return Arrays.stream(type.getDeclaredAnnotations())
        .map(each -> each.annotationType().getCanonicalName())
        .toList();
  }

  @Override
  public Optional<Declaration.Values> annotation(@NonNull Class<? extends Annotation> annotation) {
    return Arrays.stream(type.getDeclaredAnnotations())
        .filter(each -> each.annotationType().getCanonicalName().equals(annotation.getCanonicalName()))
        .<Declaration.Values>map(Reflected::new)
        .findFirst();
  }

  @Override
  public List<Declaration.Type> annotated() {
    return Arrays.stream(type.getDeclaredAnnotations())
        .map(Annotation::annotationType)
        .<Declaration.Type>map(Loaded::new)
        .toList();
  }

  @Override
  public List<Declaration.Method> methods() {
    return Arrays.stream(type.getDeclaredMethods())
        .filter(method -> !method.isSynthetic() && !method.isBridge())
        .sorted(Comparator.comparing(Method::getName))
        .<Declaration.Method>map(Defined::new)
        .toList();
  }

  @Override
  public Optional<Declaration.Use> of() {
    return Arrays.stream(type.getAnnotatedInterfaces())
        .filter(AnnotatedParameterizedType.class::isInstance)
        .map(AnnotatedParameterizedType.class::cast)
        .filter(each -> each.getType() instanceof ParameterizedType parameterized
            && parameterized.getRawType() instanceof Class<?> raw && Layout.Kind.reads(raw.getCanonicalName()))
        .<Declaration.Use>map(each -> new Typed(each.getAnnotatedActualTypeArguments()[0]))
        .findFirst();
  }

  @Override
  public List<Declaration.Component> components() {
    return type.isRecord()
        ? Arrays.stream(type.getRecordComponents())
            .map(component -> new Declaration.Component(component.getName(), new Typed(component.getAnnotatedType()),
                Optional.ofNullable(component.getAnnotation(Parameter.class)).map(Reflected::new)))
            .toList()
        : List.of();
  }

  @Override
  public boolean record() {
    return type.isRecord();
  }

  @Override
  public boolean empty() {
    return Arrays.stream(type.getDeclaredMethods()).allMatch(each -> each.isSynthetic() || each.isBridge())
        && type.getDeclaredFields().length == 0 && type.getDeclaredClasses().length == 0;
  }

  /**
   * An annotation's values, read through its elements: enum constants by
   * name, classes by canonical name.
   *
   * @param annotation the annotation
   */
  record Reflected(@NonNull Annotation annotation) implements Declaration.Values {

    @Override
    public List<String> strings(@NonNull String key) {
      return values(key).stream()
          .map(value -> switch (value) {
            case Enum<?> constant -> constant.name();
            case Class<?> named -> named.getCanonicalName();
            default -> String.valueOf(value);
          })
          .toList();
    }

    @Override
    public List<Declaration.Type> types(@NonNull String key) {
      return values(key).stream()
          .filter(Class.class::isInstance)
          .<Declaration.Type>map(value -> new Loaded((Class<?>) value))
          .toList();
    }

    @Override
    public List<Declaration.Values> annotations(@NonNull String key) {
      return values(key).stream()
          .filter(Annotation.class::isInstance)
          .<Declaration.Values>map(value -> new Reflected((Annotation) value))
          .toList();
    }

    /**
     * Returns an element's values, one for a single value, in order for an
     * array.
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

  /**
   * A method written in a declared type.
   *
   * @param method the method
   */
  record Defined(@NonNull Method method) implements Declaration.Method {

    @Override
    public String name() {
      return method.getName();
    }

    @Override
    public List<String> annotations() {
      return Arrays.stream(method.getDeclaredAnnotations())
          .map(each -> each.annotationType().getCanonicalName())
          .toList();
    }

    @Override
    public Optional<Declaration.Values> annotation(@NonNull Class<? extends Annotation> annotation) {
      return Arrays.stream(method.getDeclaredAnnotations())
          .filter(each -> each.annotationType().getCanonicalName().equals(annotation.getCanonicalName()))
          .<Declaration.Values>map(Reflected::new)
          .findFirst();
    }

    @Override
    public List<Declaration.Type> annotated() {
      return Arrays.stream(method.getDeclaredAnnotations())
          .map(Annotation::annotationType)
          .<Declaration.Type>map(Loaded::new)
          .toList();
    }

    @Override
    public Declaration.Use returns() {
      return new Typed(method.getAnnotatedReturnType());
    }

    @Override
    public List<Declaration.Use> arguments() {
      return Arrays.stream(method.getAnnotatedParameterTypes()).<Declaration.Use>map(Typed::new).toList();
    }

    @Override
    public boolean defaulted() {
      return method.isDefault();
    }

    @Override
    public boolean abstracted() {
      return Modifier.isAbstract(method.getModifiers());
    }

    @Override
    public boolean exposed() {
      return Modifier.isPublic(method.getModifiers());
    }

    @Override
    public boolean instance() {
      return !Modifier.isStatic(method.getModifiers());
    }

    @Override
    public Optional<String> statement() {
      return Registration.statement(method.getDeclaringClass(), method.getName());
    }
  }

  /**
   * A type where it is used, with the annotations written on it.
   *
   * @param use the type as written
   */
  record Typed(@NonNull AnnotatedType use) implements Declaration.Use {

    @Override
    public String qualified() {
      return switch (use.getType()) {
        case Class<?> named -> named.getCanonicalName();
        case ParameterizedType parameterized when parameterized.getRawType() instanceof Class<?> raw ->
            raw.getCanonicalName();
        default -> use.getType().getTypeName();
      };
    }

    @Override
    public Optional<Declaration.Type> type() {
      return switch (use.getType()) {
        case Class<?> named -> Optional.of(new Loaded(named));
        case ParameterizedType parameterized when parameterized.getRawType() instanceof Class<?> raw ->
            Optional.of(new Loaded(raw));
        default -> Optional.empty();
      };
    }

    @Override
    public boolean collared() {
      return use.isAnnotationPresent(Collared.class);
    }

    @Override
    public List<Declaration.Use> arguments() {
      return use instanceof AnnotatedParameterizedType parameterized
          ? Arrays.stream(parameterized.getAnnotatedActualTypeArguments()).<Declaration.Use>map(Typed::new).toList()
          : List.of();
    }
  }
}
