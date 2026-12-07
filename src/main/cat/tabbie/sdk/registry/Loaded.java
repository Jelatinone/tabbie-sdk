package cat.tabbie.sdk.registry;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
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
  public String binary() {
    return type.getName();
  }

  @Override
  public boolean interfaced() {
    return type.isInterface();
  }

  @Override
  public Optional<Declaration.Type> enclosing() {
    return Optional.ofNullable(type.getEnclosingClass()).map(Loaded::new);
  }

  @Override
  public List<Declaration.Use> extended() {
    return Stream.concat(Stream.ofNullable(type.getAnnotatedSuperclass()), Arrays.stream(type.getAnnotatedInterfaces()))
        .filter(each -> each.getType() != Object.class)
        .<Declaration.Use>map(Typed::new)
        .toList();
  }

  @Override
  public List<Declaration.Type> nested() {
    return Arrays.stream(type.getDeclaredClasses()).<Declaration.Type>map(Loaded::new).toList();
  }

  @Override
  public List<Declaration.Values> annotations() {
    return Reflected.on(type);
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
  public List<Declaration.Component> components() {
    return type.isRecord()
        ? Arrays.stream(type.getRecordComponents())
            .map(component -> new Declaration.Component(component.getName(), new Typed(component.getAnnotatedType()),
                Reflected.on(component)))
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

    /**
     * Reads the annotations written on something reflection sees: a type, a
     * method, a record component, or a type where it is used.
     *
     * @param element what they are written on
     * @return their values, in the order they are written
     */
    static List<Declaration.Values> on(@NonNull AnnotatedElement element) {
      return Arrays.stream(element.getDeclaredAnnotations()).<Declaration.Values>map(Reflected::new).toList();
    }

    @Override
    public Declaration.Type type() {
      return new Loaded(annotation.annotationType());
    }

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
    public List<Declaration.Values> annotations() {
      return Reflected.on(method);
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
    public List<Declaration.Values> annotations() {
      return Reflected.on(use);
    }

    @Override
    public List<Declaration.Use> arguments() {
      return use instanceof AnnotatedParameterizedType parameterized
          ? Arrays.stream(parameterized.getAnnotatedActualTypeArguments()).<Declaration.Use>map(Typed::new).toList()
          : List.of();
    }
  }
}
