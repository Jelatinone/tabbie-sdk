package cat.tabbie.sdk.registry;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.shape.Layout;
import lombok.NonNull;

/**
 * One rule a declaration is checked by, checked by the processor while a
 * module compiles and by the registry when it loads one, so both refuse the
 * same declarations with the same {@link Reason.Declaration reasons}.
 *
 * <p>
 * A rule is a record of what it asks for, and does one job: it judges one
 * place, and refuses it with one kind of refusal, saying what is wrong and how
 * to put it right. The walk builds each rule a declaration is under from its
 * components, handing over each by its type:
 * <ul>
 * <li>{@code Declaration.Type}, the declared type, and {@code Declaration},
 * its declaration;</li>
 * <li>one place: a {@code Declaration.Element}, the type and each member
 * carrying what the rule is named by; a {@code Declaration.Method}, each such
 * method; a {@code Declaration.Method} with a {@code Declaration.Use}, each
 * argument of each such method; or a {@code Declaration.Component}, each such
 * component. Every member is such a member when a type the declaration
 * extends names the rule;</li>
 * <li>its {@link Layout} and its {@link Metatabbie.Retained}, each worked out
 * once for every rule;</li>
 * <li>at load only, the loaded {@code Class} and the {@link Registry}. A rule
 * asking for either runs at load, and the rest run both while a module
 * compiles and at load.</li>
 * </ul>
 *
 * <p>
 * An annotation or type names its rules with {@link Ruled}, in the order they
 * run, and each sits beside it. A declaration is under the rules named on the
 * annotations written on it and its methods, and on every type it extends, on
 * those annotations' own annotations, and on the types it extends themselves.
 * Every rule runs, but one marked {@link Require @Require} runs at a place
 * only once the rules it requires passed there.
 */
@Ruled({Rule.IsRecord.class, Rule.AsksForHandedComponents.class})
public interface Rule {

  /**
   * Judges the place this rule was built for.
   *
   * @return the refusal, or empty when the place passes
   */
  @NonNull
  Optional<Reason.Declaration> refusal();

  /**
   * A rule is a record of what it asks for, so the walk can build it.
   *
   * @param type the declared type
   */
  record IsRecord(@NonNull Declaration.Type type) implements Rule {

    @Override
    public Optional<Reason.Declaration> refusal() {
      return type.isExactly(Rule.class) || type.record()
          ? Optional.empty()
          : Optional.of(Reason.Declaration.of(IsRecord.class, type.display(), "%s is a rule, but isn't a record.")
              .withFix(new Fix.Help("Make it a record of what it asks for.")));
    }
  }

  /**
   * A rule asks only for what the walk hands over, each once.
   *
   * @param type      the rule
   * @param component one of what it asks for
   */
  record AsksForHandedComponents(@NonNull Declaration.Type type,
      @NonNull Declaration.Component component) implements Rule {

    /**
     * What the walk hands over.
     */
    private static final Set<Class<?>> HANDED = Set.of(Declaration.class, Declaration.Type.class,
        Declaration.Element.class, Declaration.Method.class, Declaration.Use.class, Declaration.Component.class,
        Layout.class, Metatabbie.Retained.class, Class.class, Registry.class);

    @Override
    public Optional<Reason.Declaration> refusal() {
      String asked = component.type().qualified();
      String at = type.display(component);
      String shown = component.type().type().map(Declaration.Type::name).orElse(asked);
      Fix fix = new Fix.Help("""
          Ask for the declared type, one place, its Layout or Retained, or, at load, the loaded Class or the \
          Registry, each once.""");
      if (HANDED.stream().noneMatch(handed -> handed.getCanonicalName().equals(asked))) {
        return Optional.of(Reason.Declaration.of(AsksForHandedComponents.class, at,
            "%s asks for a %s, which isn't handed over.",
            shown).withFix(fix));
      }
      return type.components().stream().filter(each -> each.type().qualified().equals(asked)).count() > 1
          ? Optional.of(Reason.Declaration.of(AsksForHandedComponents.class, at, "%s asks for a %s twice.",
              shown).withFix(fix))
          : Optional.empty();
    }
  }

  /**
   * Checks a declaration as written by every rule it is under, as the
   * processor does while a module compiles and the registry when it loads
   * one.
   *
   * @param declaration the declaration
   * @return every refusal, in the order the rules run, empty when it passes
   */
  static List<Reason.Declaration> checkAll(@NonNull Declaration declaration) {
    return judge(declaration, Map.of());
  }

  /**
   * Checks a declaration, as the registry loads it, by every rule it is
   * under that asks for the loaded class or the registry.
   *
   * @param type        the declared type, as loaded
   * @param declaration the declaration
   * @param registry    the registry, read
   * @return every refusal, in the order the rules run, empty when it passes
   */
  static List<Reason> loadAll(@NonNull Class<?> type, @NonNull Declaration declaration,
      @NonNull Registry registry) {
    return List.copyOf(judge(declaration, Map.of(Class.class, type, Registry.class, registry)));
  }

  /**
   * Walks a declaration: builds every rule it is under, at each place each
   * judges, and runs them in order, each marked {@link Require} only where
   * what it requires passed.
   *
   * @param declaration the declaration
   * @param loading     what loading hands over, empty while a module
   *                    compiles
   * @return every refusal, in the order the rules run
   */
  private static List<Reason.Declaration> judge(Declaration declaration, Map<Class<?>, Object> loading) {
    Declaration.Type type = declaration.type();
    Map<Class<?>, Object> shared = new HashMap<>(loading);
    shared.put(Declaration.class, declaration);
    shared.put(Declaration.Type.class, type);
    Map<String, Set<Class<?>>> stopped = new HashMap<>();
    List<Reason.Declaration> refusals = new ArrayList<>();
    Map<Class<? extends Rule>, Set<String>> rules = ruling(type);
    ordered(rules.keySet()).forEach(rule -> {
      Set<String> subjects = rules.get(rule);
      List<Class<?>> asks = Stream.of(rule.getRecordComponents()).<Class<?>>map(RecordComponent::getType).toList();
      if ((asks.contains(Class.class) || asks.contains(Registry.class)) == loading.isEmpty()) {
        return;
      }
      places(type, asks, subjects).forEach((place, handed) -> {
        if (held(rule, place, stopped)) {
          stopped.computeIfAbsent(place, _ -> new HashSet<>()).add(rule);
          return;
        }
        build(rule, type, shared, handed).refusal().ifPresent(refused -> {
          refusals.add(refused);
          stopped.computeIfAbsent(place, _ -> new HashSet<>()).add(rule);
        });
      });
    });
    return refusals;
  }

  /**
   * Orders rules as they are named, moving each after the rules it
   * requires, so what it requires has run at each place before it.
   *
   * @param rules the rules, as named
   * @return the rules, in the order they run
   * @throws IllegalStateException when rules require each other, which
   *                               {@link Require.WithoutCycle} refuses while
   *                               the SDK compiles
   */
  private static List<Class<? extends Rule>> ordered(Set<Class<? extends Rule>> rules) {
    List<Class<? extends Rule>> pending = new ArrayList<>(rules);
    List<Class<? extends Rule>> ordered = new ArrayList<>();
    while (!pending.isEmpty()) {
      Class<? extends Rule> next = pending.stream()
          .filter(rule -> required(rule).stream().noneMatch(pending::contains))
          .findFirst()
          .orElseThrow(() -> new IllegalStateException(String.format("%s require each other through @Require.",
              pending.stream().map(Class::getName).collect(Collectors.joining(", ")))));
      pending.remove(next);
      ordered.add(next);
    }
    return ordered;
  }

  /**
   * Returns the rules a rule requires, by its {@link Require}.
   *
   * @param rule the rule
   * @return the rules, empty when it requires none
   */
  private static List<Class<? extends Rule>> required(Class<? extends Rule> rule) {
    return Optional.ofNullable(rule.getAnnotation(Require.class))
        .map(require -> List.of(require.value()))
        .orElse(List.of());
  }

  /**
   * Finds the rules a type is under, in the order they run: those named on
   * it and every type it extends, and on the annotations written on any of
   * them or their methods, and on those annotations' own annotations.
   *
   * @param type the type
   * @return each rule, with the names of what named it
   */
  private static Map<Class<? extends Rule>, Set<String>> ruling(Declaration.Type type) {
    Map<Class<? extends Rule>, Set<String>> rules = new LinkedHashMap<>();
    for (Declaration.Type each : type.lineage()) {
      // An annotation's rules check where it is written, not the annotation itself
      if (!each.is(Annotation.class)) {
        named(each, each.qualified(), rules, new HashSet<>());
      }
      Stream.concat(Stream.<Declaration.Element>of(each), each.methods().stream())
          .flatMap(element -> element.annotated().stream())
          .forEach(annotation -> {
            named(annotation, annotation.qualified(), rules, new HashSet<>());
            annotation.annotated().forEach(meta -> named(meta, meta.qualified(), rules, new HashSet<>()));
          });
    }
    return rules;
  }

  /**
   * Adds the rules an annotation or type names, and inherits those of each
   * annotation or type it names that carries {@code @Ruled}, where it names
   * it. Inherited rules are the subject's own, so they judge what carries or
   * extends it.
   *
   * @param naming  the annotation or type
   * @param subject the name of what the declaration carries or extends, which
   *                put it under these rules
   * @param rules   the rules found so far, which this adds to
   * @param seen    the annotations and types followed, so none is twice
   * @throws IllegalStateException when a value is neither a rule nor carries
   *                               {@code @Ruled}
   */
  private static void named(Declaration.Type naming, String subject, Map<Class<? extends Rule>, Set<String>> rules,
      Set<String> seen) {
    if (!seen.add(naming.qualified())) {
      return;
    }
    naming.annotation(Ruled.class).stream()
        .flatMap(ruled -> ruled.types("value").stream())
        .forEach(named -> {
          if (named.is(Rule.class)) {
            rules.computeIfAbsent(load(named), _ -> new LinkedHashSet<>()).add(subject);
          } else if (named.has(Ruled.class)) {
            named(named, subject, rules, seen);
          } else {
            throw new IllegalStateException(String.format("%s names %s in @Ruled, which is neither a rule nor ruled.",
                naming.qualified(), named.qualified()));
          }
        });
  }

  /**
   * Lists the places a rule judges, each with what it hands over: the type
   * itself, or each element, method, argument or component carrying what the
   * rule is named by.
   *
   * @param type     the declared type
   * @param asks     the types of what the rule asks for
   * @param subjects the names of what put the type under the rule
   * @return each place by its key, with what it hands over
   */
  private static Map<String, Map<Class<?>, Object>> places(Declaration.Type type, List<Class<?>> asks,
      Set<String> subjects) {
    boolean extended = type.lineage().stream().anyMatch(each -> subjects.contains(each.qualified()));
    Predicate<Declaration.Annotated> carries = element -> extended || element.annotated().stream()
        .anyMatch(annotation -> subjects.contains(annotation.qualified()) || annotation.annotated().stream()
            .anyMatch(meta -> subjects.contains(meta.qualified())));
    Map<String, Map<Class<?>, Object>> places = new LinkedHashMap<>();
    if (asks.contains(Declaration.Element.class)) {
      if (carries.test(type)) {
        places.put("", Map.of(Declaration.Element.class, type));
      }
      type.methods().stream().filter(carries)
          .forEach(method -> places.put(key(method), Map.of(Declaration.Element.class, method)));
      type.components().stream().filter(carries)
          .forEach(component -> places.put(key(component), Map.of(Declaration.Element.class, component)));
    } else if (asks.contains(Declaration.Method.class)) {
      for (Declaration.Method method : type.methods().stream().filter(carries).toList()) {
        if (!asks.contains(Declaration.Use.class)) {
          places.put(key(method), Map.of(Declaration.Method.class, method));
          continue;
        }
        List<Declaration.Use> arguments = method.arguments();
        for (int index = 0; index < arguments.size(); index++) {
          places.put(String.format("%s/%d", key(method), index), Map.of(Declaration.Method.class, method,
              Declaration.Use.class, arguments.get(index)));
        }
      }
    } else if (asks.contains(Declaration.Component.class)) {
      type.components().stream().filter(carries)
          .forEach(component -> places.put(key(component), Map.of(Declaration.Component.class, component)));
    } else {
      places.put("", Map.of());
    }
    return places;
  }

  /**
   * Names a method as a place, by its name and what it takes.
   *
   * @param method the method
   * @return the key, such as {@code m:start(java.util.List)}
   */
  private static String key(Declaration.Method method) {
    return String.format("m:%s(%s)", method.name(), method.arguments().stream()
        .map(Declaration.Use::qualified)
        .collect(Collectors.joining(",")));
  }

  /**
   * Names a record component as a place.
   *
   * @param component the component
   * @return the key, such as {@code c:main}
   */
  private static String key(Declaration.Component component) {
    return String.format("c:%s", component.name());
  }

  /**
   * Whether a rule is held at a place: it is marked {@link Require}, and a
   * rule it requires refused, or was itself held, there or at a wider place.
   *
   * @param rule    the rule
   * @param place   the place's key
   * @param stopped the rules that refused or were held, by place
   * @return true when it is held
   */
  private static boolean held(Class<? extends Rule> rule, String place, Map<String, Set<Class<?>>> stopped) {
    List<Class<? extends Rule>> requires = required(rule);
    return widening(place).anyMatch(each -> requires.stream()
        .anyMatch(required -> stopped.getOrDefault(each, Set.of()).contains(required)));
  }

  /**
   * Lists a place and the wider places it lies in, nearest first: an
   * argument, then its method, then the type.
   *
   * @param place the place's key
   * @return the keys
   */
  private static Stream<String> widening(String place) {
    List<String> keys = new ArrayList<>(List.of(place));
    if (place.contains("/")) {
      keys.add(place.substring(0, place.lastIndexOf('/')));
    }
    if (!place.isEmpty()) {
      keys.add("");
    }
    return keys.stream();
  }

  /**
   * Builds a rule, handing over what each of its components asks for.
   *
   * @param rule   the rule's record
   * @param type   the declared type
   * @param shared what every rule on the declaration shares, which this adds
   *               to as it works out a layout or what it retains
   * @param handed what the place hands over
   * @return the rule
   * @throws IllegalStateException when a component asks for what isn't
   *                               handed over, or the rule can't be built
   */
  private static Rule build(Class<? extends Rule> rule, Declaration.Type type, Map<Class<?>, Object> shared,
      Map<Class<?>, Object> handed) {
    RecordComponent[] components = rule.getRecordComponents();
    Object[] values = new Object[components.length];
    for (int index = 0; index < components.length; index++) {
      Class<?> asked = components[index].getType();
      values[index] = handed.containsKey(asked) ? handed.get(asked) : shared.computeIfAbsent(asked, each -> {
        if (each == Layout.class) {
          return Layout.of(type);
        }
        if (each == Metatabbie.Retained.class) {
          return Metatabbie.Retained.of(type);
        }
        throw new IllegalStateException(String.format("%s asks for a %s, which isn't handed over.",
            rule.getName(), each.getSimpleName()));
      });
    }
    try {
      return rule.getDeclaredConstructor(Stream.of(components).map(RecordComponent::getType).toArray(Class<?>[]::new))
          .newInstance(values);
    } catch (InvocationTargetException exception) {
      if (exception.getCause() instanceof RuntimeException cause) {
        throw cause;
      }
      throw new IllegalStateException(String.format("%s can't be built.", rule.getName()), exception);
    } catch (ReflectiveOperationException exception) {
      throw new IllegalStateException(String.format("%s can't be built.", rule.getName()), exception);
    }
  }

  /**
   * Loads a rule's class by its binary name.
   *
   * @param rule the rule, as a reader sees it
   * @return the class
   * @throws IllegalStateException when it can't be loaded, which every one of
   *                               the SDK's rules can
   */
  private static Class<? extends Rule> load(Declaration.Type rule) {
    try {
      return Class.forName(rule.binary(), true, Rule.class.getClassLoader()).asSubclass(Rule.class);
    } catch (ClassNotFoundException | LinkageError exception) {
      throw new IllegalStateException(String.format("%s can't be loaded as one of the SDK's rules.",
          rule.qualified()), exception);
    }
  }
}
