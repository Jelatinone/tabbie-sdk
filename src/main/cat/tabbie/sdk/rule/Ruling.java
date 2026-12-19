package cat.tabbie.sdk.rule;

import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Annotated;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Values;
import cat.tabbie.sdk.failure.Reason;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * The rules a declared type is under, found once, with the elements of the
 * type each runs at, in the order they run, and the walk that runs them. An
 * element is under the rules named by each annotation written on it, and by
 * those annotations' own annotations; a type is under the rules it and each
 * type it extends name, too.
 *
 * <p>
 * Each walk processes every rule at each element it runs at, and keeps each
 * outcome: a rule another reads, through {@link Require @Require}, is worked
 * out first, where it is first asked for, at the same element. A rule marked
 * {@code @Require} runs at an element only where each rule it requires ran
 * and didn't refuse; a rule reading another's part runs only where that rule
 * ran, and, reading the part as it is, only where it declared one. Where a
 * rule isn't written, it has the part it
 * {@link Rule#inheritsFrom(Element) inherits}, if any, and a rule requiring
 * it runs wherever it has one.
 *
 * @param type  the declared type
 * @param rules each rule's record, in the order they run, with the elements
 *              of the type it is written at: the rules written around the
 *              type, on what it extends or is inside, too, with none, since
 *              their parts may reach it
 */
public record Ruling(@NonNull Type type, @NonNull Map<Class<?>, List<Element>> rules) {

  /**
   * Copies the rules and their elements, keeping their order.
   */
  public Ruling {
    Map<Class<?>, List<Element>> copied = new LinkedHashMap<>();
    rules.forEach((rule, elements) -> copied.put(rule, List.copyOf(elements)));
    rules = Collections.unmodifiableMap(copied);
  }

  /**
   * Finds the rules a type is under, at each of its elements, in the order
   * they run, and those written around it: a rule runs after the rules it
   * requires.
   *
   * @param type the type
   * @return its ruling
   * @throws IllegalStateException when rules require each other, which
   *                               {@link Require.WithoutCycle} refuses while
   *                               the SDK compiles
   */
  public static Ruling of(@NonNull Type type) {
    Map<Class<?>, List<Element>> found = new LinkedHashMap<>();
    for (Element element : elements(type)) {
      under(element).forEach(rule -> found.computeIfAbsent(rule, _ -> new ArrayList<>()).add(element));
    }
    Stream.concat(type.lineage().stream().skip(1), Stream.iterate(type.outer(), Optional::isPresent,
        each -> each.flatMap(Type::outer)).map(Optional::orElseThrow))
        .flatMap(around -> elements(around).stream())
        .forEach(element -> under(element).forEach(rule -> found.computeIfAbsent(rule, _ -> new ArrayList<>())));
    Map<Class<?>, List<Element>> ordered = new LinkedHashMap<>();
    ordered(found.keySet()).forEach(rule -> ordered.put(rule, found.get(rule)));
    return new Ruling(type, ordered);
  }

  /**
   * Checks the declaration by every compile rule it is under, as the
   * processor does while a module compiles and the registry when it loads
   * one.
   *
   * @return every refusal, in the order the rules run, empty when it passes
   * @throws IllegalStateException when a rule can't read what it judges, or
   *                               refuses with another kind of reason
   */
  public List<Reason.Declaration> check() {
    Walk walk = new Walk(Map.of());
    List<Reason.Declaration> refusals = new ArrayList<>();
    rules.keySet().forEach(rule -> {
      if (!Rule.Compile.class.isAssignableFrom(rule)) {
        return;
      }
      for (Element element : walk.at(rule)) {
        Optional<Outcome<?>> outcome;
        try {
          outcome = walk.outcome(rule, element);
        } catch (IOException exception) {
          throw new IllegalStateException(String.format("%s failed to read a declaration.", rule.getName()),
              exception);
        }
        if (outcome.orElse(null) instanceof Outcome.Refuses<?>(Reason reason)) {
          if (!(reason instanceof Reason.Declaration declaration)) {
            throw new IllegalStateException(String.format("%s judges declarations, but refused with a %s.",
                rule.getName(), reason.getClass().getSimpleName()));
          }
          refusals.add(declaration);
        }
      }
    });
    return refusals;
  }

  /**
   * Runs every runtime rule it is under that can be handed what it asks
   * for, such as the loaded class and the registry, as the registry does when
   * it loads a module. A runtime rule asking for anything else, or requiring
   * a rule that does, is passed over.
   *
   * @param handed what the runner hands, by type, such as
   *               {@code Map.of(Class.class, loaded, Registry.class, registry)}
   * @return every refusal, in the order the rules run, empty when it passes
   * @throws IOException when a rule can't read what it judges
   */
  public List<Reason> run(@NonNull Map<Class<?>, Object> handed) throws IOException {
    Walk walk = new Walk(handed);
    List<Reason> refusals = new ArrayList<>();
    for (Map.Entry<Class<?>, List<Element>> entry : rules.entrySet()) {
      if (!Rule.Runtime.class.isAssignableFrom(entry.getKey()) || !walk.handable(entry.getKey())) {
        continue;
      }
      for (Element element : walk.at(entry.getKey())) {
        if (walk.outcome(entry.getKey(), element).orElse(null) instanceof Outcome.Refuses<?>(Reason reason)) {
          refusals.add(reason);
        }
      }
    }
    return refusals;
  }

  /**
   * Gathers the parts of one kind the rules declare: the compile rules', and
   * those of the runtime rules that can be handed what they ask for, as the
   * registry gathers each module's claims.
   *
   * @param <Part>  the kind
   * @param handed  what the runner hands, by type
   * @param kind    the kind, such as {@code Claim.class}
   * @return the parts, in the order the rules run, empty when none declares
   *         one
   * @throws IOException when a rule can't read what it judges
   */
  public <Part> List<Part> declared(@NonNull Map<Class<?>, Object> handed, @NonNull Class<Part> kind)
      throws IOException {
    Walk walk = new Walk(handed);
    List<Part> parts = new ArrayList<>();
    for (Map.Entry<Class<?>, List<Element>> entry : rules.entrySet()) {
      Class<?> rule = entry.getKey();
      if (!declares(rule, kind) || Rule.Runtime.class.isAssignableFrom(rule) && !walk.handable(rule)) {
        continue;
      }
      for (Element element : walk.at(rule)) {
        walk.outcome(rule, element).flatMap(Outcome::declared).filter(kind::isInstance).map(kind::cast)
            .ifPresent(parts::add);
      }
    }
    return parts;
  }

  /**
   * Whether a rule declares parts of a kind, by the part its kind names.
   *
   * @param rule the rule's record
   * @param kind the kind
   * @return true when its part is the kind, or one of it
   */
  private static boolean declares(Class<?> rule, Class<?> kind) {
    return Stream.of(rule.getGenericInterfaces())
        .filter(java.lang.reflect.ParameterizedType.class::isInstance)
        .map(java.lang.reflect.ParameterizedType.class::cast)
        .filter(each -> each.getRawType() == Rule.Compile.class || each.getRawType() == Rule.Runtime.class)
        .map(each -> each.getActualTypeArguments()[0])
        .map(part -> part instanceof java.lang.reflect.ParameterizedType parameterized
            ? parameterized.getRawType()
            : part)
        .anyMatch(part -> part instanceof Class<?> declared && kind.isAssignableFrom(declared));
  }

  /**
   * One walk of the ruling: what its runner hands, and each outcome worked
   * out so far.
   */
  @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
  private final class Walk {

    Map<Class<?>, Object> handed;

    Map<Key, Optional<Outcome<?>>> outcomes = new HashMap<>();

    Set<Key> pending = new HashSet<>();

    Map<Element, Set<Class<?>>> placed = new HashMap<>();

    /**
     * Starts a walk.
     *
     * @param handed what the runner hands, by type
     */
    Walk(Map<Class<?>, Object> handed) {
      this.handed = Map.copyOf(handed);
    }

    /**
     * Returns the elements of the type a rule runs at: where it is written,
     * and, for a rule requiring one that inherits, wherever that one has a
     * part.
     *
     * @param rule the rule's record
     * @return the elements, in the order the type gives them
     * @throws IllegalStateException when a rule can't read what it judges
     */
    List<Element> at(Class<?> rule) {
      if (Ruling.required(rule).stream().noneMatch(Ruling::inherits)) {
        return rules.get(rule);
      }
      List<Element> found = new ArrayList<>();
      for (Element element : elements(type)) {
        try {
          if (runs(rule, element)) {
            found.add(element);
          }
        } catch (IOException exception) {
          throw new IllegalStateException(String.format("%s failed to read a declaration.", rule.getName()),
              exception);
        }
      }
      return found;
    }

    /**
     * Whether a rule runs at an element: it is written there, or it requires
     * a rule inheriting a part there.
     *
     * @param rule    the rule's record
     * @param element the element
     * @return true when it runs there
     * @throws IOException when a required rule can't read what it judges
     */
    boolean runs(Class<?> rule, Element element) throws IOException {
      if (placed.computeIfAbsent(element, Ruling::under).contains(rule)) {
        return true;
      }
      for (Class<?> required : Ruling.required(rule)) {
        if (inherits(required) && outcome(required, element).flatMap(Outcome::declared).isPresent()) {
          return true;
        }
      }
      return false;
    }

    /**
     * Whether a runtime rule can be handed everything it asks for, and every
     * runtime rule it requires can be too.
     *
     * @param rule the rule's record
     * @return true when it can be built
     */
    boolean handable(Class<?> rule) {
      return Stream.of(rule.getRecordComponents())
          .allMatch(component -> component.isAnnotationPresent(Require.class) || component.getType().isAnnotation()
              || handed.containsKey(component.getType()))
          && Ruling.required(rule).stream()
              .filter(Rule.Runtime.class::isAssignableFrom)
              .allMatch(this::handable);
    }

    /**
     * Works out a rule's outcome at an element, once.
     *
     * @param rule    the rule's record
     * @param element the element
     * @return the outcome, or empty when the rule doesn't run there
     * @throws IOException when the rule can't read what it judges
     */
    Optional<Outcome<?>> outcome(Class<?> rule, Element element) throws IOException {
      Key key = new Key(rule, element);
      if (outcomes.containsKey(key)) {
        return outcomes.get(key);
      }
      if (!pending.add(key)) {
        throw new IllegalStateException(String.format("%s requires itself through @Require.", rule.getName()));
      }
      Optional<Outcome<?>> outcome = work(rule, element);
      pending.remove(key);
      outcomes.put(key, outcome);
      return outcome;
    }

    /**
     * Builds a rule at an element and processes it there, unless it doesn't
     * run there.
     *
     * @param rule    the rule's record
     * @param element the element
     * @return the outcome, or empty when the rule doesn't run there
     * @throws IOException when the rule can't read what it judges
     */
    private Optional<Outcome<?>> work(Class<?> rule, Element element) throws IOException {
      if (!runs(rule, element)) {
        return inherits(rule) ? inherited(rule, element) : Optional.empty();
      }
      for (Class<?> required : Optional.ofNullable(rule.getAnnotation(Require.class))
          .map(require -> List.<Class<?>>of(require.value()))
          .orElse(List.of())) {
        Optional<Outcome<?>> found = outcomeFor(rule, required, element);
        if (found.isEmpty() || found.get() instanceof Outcome.Refuses<?>) {
          return Optional.empty();
        }
      }
      RecordComponent[] components = rule.getRecordComponents();
      Object[] values = new Object[components.length];
      for (int index = 0; index < components.length; index++) {
        RecordComponent component = components[index];
        Class<?> asked = component.getType();
        Require require = component.getAnnotation(Require.class);
        if (require != null) {
          Optional<Object> read = read(rule, require, asked, element);
          if (read.isEmpty()) {
            return Optional.empty();
          }
          values[index] = read.get();
        } else if (asked.isAnnotation()) {
          Class<? extends Annotation> annotation = asked.asSubclass(Annotation.class);
          Optional<Values> written = written(element, annotation);
          if (written.isEmpty()) {
            return Optional.empty();
          }
          values[index] = written.get().as(annotation);
        } else if (handed.containsKey(asked)) {
          values[index] = handed.get(asked);
        } else {
          throw new IllegalStateException(String.format("%s asks for a %s, which isn't handed over.",
              rule.getName(), asked.getSimpleName()));
        }
      }
      return Optional.of(build(rule, components, values).process(element));
    }

    /**
     * Takes the part a rule inherits at an element it isn't written at: the
     * part it has at the first element it names with one.
     *
     * @param rule    the rule's record
     * @param element the element
     * @return the part, or empty when none of those elements has one
     * @throws IOException when the rule can't read what it judges
     */
    private Optional<Outcome<?>> inherited(Class<?> rule, Element element) throws IOException {
      for (Element source : build(rule, rule.getRecordComponents(), new Object[0]).inheritsFrom(element)) {
        Optional<?> part = outcome(rule, source).flatMap(Outcome::declared);
        if (part.isPresent()) {
          return Optional.of(Outcome.of(part.get()));
        }
      }
      return Optional.empty();
    }

    /**
     * Reads what a component requires at an element: one rule's part, an
     * {@code Optional} of it, its whole outcome, or the parts several rules
     * declare.
     *
     * @param rule    the rule reading it
     * @param require the component's requirement
     * @param asked   the component's type
     * @param element the element
     * @return what the component is handed, or empty when the rule doesn't
     *         run, for want of a rule that ran or of a part
     * @throws IOException when a required rule can't read what it judges
     */
    private Optional<Object> read(Class<?> rule, Require require, Class<?> asked, Element element)
        throws IOException {
      if (asked == List.class) {
        List<Object> parts = new ArrayList<>();
        for (Class<?> required : require.value()) {
          Optional<Outcome<?>> outcome = outcomeFor(rule, required, element);
          if (outcome.isEmpty()) {
            return Optional.empty();
          }
          outcome.get().declared().ifPresent(parts::add);
        }
        return Optional.of(List.copyOf(parts));
      }
      Optional<Outcome<?>> outcome = outcomeFor(rule, require.value()[0], element);
      if (outcome.isEmpty()) {
        return Optional.empty();
      }
      if (asked == Optional.class) {
        return Optional.of(outcome.get().declared());
      }
      if (asked == Outcome.class) {
        return Optional.of(outcome.get());
      }
      return outcome.get().declared().map(Object.class::cast);
    }

    /**
     * Works out a rule's outcome at an element for a rule requiring it.
     *
     * @param rule     the rule requiring it
     * @param required the required rule's record
     * @param element  the element
     * @return the outcome, or empty when it doesn't run there
     * @throws IOException when the required rule can't read what it judges
     */
    private Optional<Outcome<?>> outcomeFor(Class<?> rule, Class<?> required, Element element)
        throws IOException {
      if (Rule.Compile.class.isAssignableFrom(rule) && Rule.Runtime.class.isAssignableFrom(required)) {
        throw new IllegalStateException(String.format("%s is a compile rule, but requires %s, a runtime rule.",
            rule.getName(), required.getName()));
      }
      return outcome(required, element);
    }
  }

  /**
   * One rule at one element.
   *
   * @param rule    the rule's record
   * @param element the element
   */
  private record Key(Class<?> rule, Element element) {
  }

  /**
   * Whether a rule says where it inherits from.
   *
   * @param rule the rule's record
   * @return true when it overrides {@link Rule#inheritsFrom(Element)}
   */
  private static boolean inherits(Class<?> rule) {
    try {
      return rule.getMethod("inheritsFrom", Element.class).getDeclaringClass() != Rule.class;
    } catch (NoSuchMethodException exception) {
      return false;
    }
  }

  /**
   * Returns the elements of a type rules run at: the type, then its methods,
   * fields, constructors and components.
   *
   * @param type the type
   * @return the elements, the type first
   */
  private static List<Element> elements(Type type) {
    List<Element> elements = new ArrayList<>(List.of(type));
    elements.addAll(type.methods());
    elements.addAll(type.fields());
    elements.addAll(type.constructors());
    if (type instanceof Type.Record record) {
      elements.addAll(record.components());
    }
    return elements;
  }

  /**
   * Returns the rules an element is under: those named by each annotation
   * written on it and by those annotations' own annotations, and, for a type,
   * those it and each type it extends name. An annotation's own rules run
   * where it is written, so a type that is an annotation isn't under them.
   *
   * @param element the element
   * @return the rules, as found
   */
  private static Set<Class<?>> under(Element element) {
    Set<Class<?>> rules = new LinkedHashSet<>();
    if (element instanceof Type type && !(type instanceof Type.Annotation)) {
      type.lineage().stream()
          .filter(each -> !(each instanceof Type.Annotation))
          .forEach(each -> named(each, rules, new HashSet<>()));
    }
    element.annotated().forEach(annotation -> {
      named(annotation, rules, new HashSet<>());
      annotation.annotated().forEach(meta -> named(meta, rules, new HashSet<>()));
    });
    return rules;
  }

  /**
   * Orders rules as they are found, moving each after the rules it requires,
   * on itself and on its components, so what it requires has run before it.
   *
   * @param rules the rules, as found
   * @return the rules, in the order they run
   * @throws IllegalStateException when rules require each other
   */
  private static List<Class<?>> ordered(Set<Class<?>> rules) {
    List<Class<?>> pending = new ArrayList<>(rules);
    List<Class<?>> ordered = new ArrayList<>();
    while (!pending.isEmpty()) {
      Class<?> next = pending.stream()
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
   * Returns the rules a rule requires: on itself and on its components.
   *
   * @param rule the rule's record
   * @return the rules, empty when it requires none
   */
  private static List<Class<?>> required(Class<?> rule) {
    Stream<Require> components = Stream.of(rule.getRecordComponents())
        .map(component -> component.getAnnotation(Require.class));
    return Stream.concat(Stream.of(rule.getAnnotation(Require.class)), components)
        .filter(each -> each != null)
        .flatMap(require -> Stream.<Class<?>>of(require.value()))
        .distinct()
        .toList();
  }

  /**
   * Adds the rules an annotation or type names, and inherits those of each
   * annotation or type it names that carries {@code @Ruled}, where it names
   * it. Inherited rules are its own, so they run where it is written, or at
   * what extends it.
   *
   * @param naming the annotation or type
   * @param rules  the rules found so far, which this adds to
   * @param seen   the annotations and types followed, so none is twice
   * @throws IllegalStateException when a value is neither a rule nor carries
   *                               {@code @Ruled}
   */
  private static void named(Type naming, Set<Class<?>> rules, Set<String> seen) {
    if (!seen.add(naming.qualified())) {
      return;
    }
    naming.annotation(Ruled.class).stream()
        .flatMap(ruled -> ruled.types("value").stream())
        .forEach(named -> {
          if (named.is(Rule.class)) {
            rules.add(load(named));
          } else if (named.has(Ruled.class)) {
            named(named, rules, seen);
          } else {
            throw new IllegalStateException(String.format("%s names %s in @Ruled, which is neither a rule nor ruled.",
                naming.qualified(), named.qualified()));
          }
        });
  }

  /**
   * Returns an annotation as written on an element: on the element itself, or
   * on an annotation written there, as a mark carries its meta-annotation.
   *
   * @param element    the element
   * @param annotation the annotation's type
   * @return its values, or empty when it isn't written there
   */
  private static Optional<Values> written(Annotated element, Class<? extends Annotation> annotation) {
    return element.annotation(annotation)
        .or(() -> element.annotated().stream()
            .flatMap(each -> each.annotation(annotation).stream())
            .findFirst());
  }

  /**
   * Builds a rule from what each of its components is handed.
   *
   * @param rule       the rule's record
   * @param components its components
   * @param values     what each is handed
   * @return the rule
   * @throws IllegalStateException when the rule can't be built
   */
  private static Rule<?> build(Class<?> rule, RecordComponent[] components, Object[] values) {
    try {
      return (Rule<?>) rule
          .getDeclaredConstructor(Stream.of(components).map(RecordComponent::getType).toArray(Class<?>[]::new))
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
   * Loads a rule's record by its binary name.
   *
   * @param rule the rule, as a reader sees it
   * @return the record
   * @throws IllegalStateException when it can't be loaded, which every one of
   *                               the SDK's rules can
   */
  private static Class<?> load(Type rule) {
    try {
      return Class.forName(rule.binary(), true, Rule.class.getClassLoader()).asSubclass(Rule.class);
    } catch (ClassNotFoundException | LinkageError exception) {
      throw new IllegalStateException(String.format("%s can't be loaded as one of the SDK's rules.",
          rule.qualified()), exception);
    }
  }
}
