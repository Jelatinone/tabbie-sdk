package cat.tabbie.sdk.rule;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Component;
import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * The rules code read together is under, and every fact they give about it: one
 * module's types while it compiles, or every loaded module's once they load.
 *
 * <p>
 * It interprets each rule once, in order, after every rule it requires. The
 * rule runs at each element it is named for, and, where a rule it requires on
 * itself gave a fact an element {@link Rule#inheritsFrom(Element) inherits},
 * at that element too. An
 * element is under the rules named with {@link Ruled @Ruled} by each
 * annotation written on it, and by what those annotations carry; a type is
 * under those it and each type it extends name.
 *
 * <p>
 * No rule asks another for anything. What a rule needs is complete before it
 * is interpreted, so nothing is worked out twice, and all there is to keep is
 * what the rules gave and refused. A rule asking for an {@link Event} waits for
 * it to happen.
 *
 * <p>
 * A type is under the rules of each type it gives a type variable carrying
 * {@code @Ruled} too, of its own or of a type it extends, as if it extended
 * that type. An annotation written on a type variable runs its rules at the
 * type declaring the variable.
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public final class Ordinance {

  Set<Element> code;

  Map<Class<?>, Set<Element>> named;

  Map<Class<?>, Require.Required> requires = new HashMap<>();

  Map<Class<?>, Relation<?>> relations = new HashMap<>();

  Set<Refused> refused = new LinkedHashSet<>();

  /**
   * Finds the rules some types are under, and orders them, with none
   * interpreted yet.
   *
   * @param types the types, each with its members
   */
  private Ordinance(Collection<Type> types) {
    code = types.stream()
        .flatMap(type -> elements(type).stream())
        .collect(Collectors.toCollection(LinkedHashSet::new));
    Map<Class<?>, Set<Element>> found = new LinkedHashMap<>();
    code.forEach(element -> under(element)
        .forEach(rule -> found.computeIfAbsent(rule, _ -> new LinkedHashSet<>()).add(element)));
    // Rules named only on what these types extend, in another module, run where a fact of theirs is inherited
    types.stream()
        .flatMap(type -> type.lineage().stream())
        .distinct()
        .filter(type -> !code.contains(type))
        .flatMap(type -> elements(type).stream())
        .flatMap(element -> under(element).stream())
        .forEach(rule -> found.computeIfAbsent(rule, _ -> new LinkedHashSet<>()));
    named = new LinkedHashMap<>();
    ordered(found.keySet()).forEach(rule -> named.put(rule, found.get(rule)));
  }

  /**
   * Reads a module's types while it compiles, interpreting their compile rules
   * alone, since other modules' facts aren't there to read.
   *
   * @param types the types, those nested in others included
   * @return the ordinance, with every fact and refusal
   * @throws IllegalStateException when rules require each other, or one can't
   *                               be built, which the rules on rules refuse
   *                               while the SDK compiles
   */
  public static Ordinance compile(@NonNull Collection<Type> types) {
    Ordinance ordinance = new Ordinance(types);
    ordinance.interpret(Rule.Compile.class);
    return ordinance;
  }

  /**
   * Reads every loaded module's types, interpreting their compile rules and
   * then, when nothing was refused, their runtime rules. A runtime rule may
   * conclude from a fact's absence, and a fact is absent for the wrong reason
   * where what gives it was refused.
   *
   * @param types the types, those nested in others included
   * @return the ordinance, with every fact and refusal
   * @throws IllegalStateException when rules require each other, or one can't
   *                               be built, which the rules on rules refuse
   *                               while the SDK compiles
   */
  public static Ordinance runtime(@NonNull Collection<Type> types) {
    Ordinance ordinance = compile(types);
    if (ordinance.refused.isEmpty()) {
      ordinance.interpret(Rule.Runtime.class);
    }
    return ordinance;
  }

  /**
   * Returns what was refused, each rule's refusal of an element once.
   *
   * @return the refusals, in the order the rules were interpreted, empty when
   *         nothing was refused
   */
  public List<Refused> refused() {
    return List.copyOf(refused);
  }

  /**
   * Returns every fact a rule gave.
   *
   * @param <Held> the kind of fact
   * @param source the rule, such as {@code Registered.NamesIdentifier.class}
   * @return the facts, each once, empty when it gave none
   */
  @SuppressWarnings("unchecked")
  public <Held extends Fact> Relation<Held> facts(@NonNull Class<? extends Rule<Held>> source) {
    return (Relation<Held>) relation(source);
  }

  /**
   * Judges something happening, by the rules asking for it at the element it
   * is about, as core does before it lets a parameter change. Nothing of it is
   * kept.
   *
   * <p>
   * An element outside what was read, such as a field of a record the SDK
   * declares, is judged by its own type's compile rules, interpreted for it.
   *
   * @param event what is happening
   * @return the refusals, in the order the rules are interpreted, empty when
   *         none refuses
   */
  public List<Refused> judge(@NonNull Event event) {
    Element about = event.about();
    if (!code.contains(about)) {
      return compile(List.of(about.around().getFirst())).judge(event);
    }
    List<Refused> judged = new ArrayList<>();
    for (Class<?> rule : named.keySet()) {
      boolean asks = Stream.of(rule.getRecordComponents())
          .anyMatch(component -> event(component) && component.getType().isInstance(event));
      List<Refused> sofar = Stream.concat(refused.stream(), judged.stream()).toList();
      if (asks && interpretableAt(rule, about, sofar)
          && processed((Rule<?>) build(rule, taken(rule, about, Optional.of(event))), about)
              instanceof Outcome.Refuses<?>(Reason reason)) {
        judged.add(new Refused(about, rule, reason));
      }
    }
    return judged;
  }

  /**
   * Interprets the rules of one kind, each once, at every element it is
   * {@link #interpretableAt interpretable at}, then judges each {@link Event}
   * they made happen. A rule asking for an event is left for
   * {@link #judge(Event)}.
   *
   * @param kind the kind, {@link Rule.Compile} or {@link Rule.Runtime}
   */
  private void interpret(Class<?> kind) {
    List<Map.Entry<Element, Event>> happening = new ArrayList<>();
    named.forEach((rule, elements) -> {
      if (!kind.isAssignableFrom(rule) || Stream.of(rule.getRecordComponents()).anyMatch(Ordinance::event)) {
        return;
      }
      Map<Element, Fact> given = new LinkedHashMap<>();
      for (Element element : code) {
        if (!interpretableAt(rule, element, refused)) {
          continue;
        }
        switch (processed((Rule<?>) build(rule, taken(rule, element, Optional.empty())), element)) {
          case Outcome.Holds<?> _ -> {
          }
          case Outcome.Gives<?>(Fact fact) -> given.put(element, fact);
          case Outcome.Happens<?>(List<Event> events) -> events.forEach(event -> happening.add(
              Map.entry(element, event)));
          case Outcome.Refuses<?>(Reason reason) -> refused.add(new Refused(element, rule, reason));
        }
      }
      Map<Element, Fact> inherited = new LinkedHashMap<>();
      if (inherits(rule)) {
        Rule<?> inheriting = (Rule<?>) build(rule, List.of());
        code.stream()
            .filter(element -> !elements.contains(element))
            .forEach(element -> inherited(inheriting, element, given)
                .ifPresent(fact -> inherited.put(element, fact)));
      }
      relations.put(rule, new Relation<>(given, inherited));
    });
    happening.forEach(each -> judge(each.getValue())
        .forEach(judged -> refused.add(new Refused(each.getKey(), judged.rule(), judged.reason()))));
  }

  /**
   * Whether a rule is interpretable at an element: it is named there, or a
   * rule it requires on itself gave a fact the element inherits; and each
   * rule it requires on itself is there too, interpretable and not refusing,
   * or with its fact inherited.
   *
   * @param rule    the rule
   * @param element the element
   * @param refused what was refused so far
   * @return true when it is
   */
  private boolean interpretableAt(Class<?> rule, Element element, Collection<Refused> refused) {
    List<Class<?>> gates = requires(rule).first().stream().<Class<?>>map(Ordinance::load).toList();
    boolean placed = named.getOrDefault(rule, Set.of()).contains(element)
        || gates.stream().anyMatch(gate -> relation(gate).inherits(element));
    return placed && gates.stream().allMatch(gate -> relation(gate).inherits(element)
        || interpretableAt(gate, element, refused)
            && refused.stream().noneMatch(each -> each.rule() == gate && each.about().equals(element)));
  }

  /**
   * Finds the fact an element inherits from a rule not named at it: that of the
   * first element the rule names with one. An element outside what was read,
   * such as another module's while this one compiles, is processed for it.
   *
   * @param rule    the rule, which requires nothing
   * @param element the element
   * @param given   the fact the rule gave at each element read
   * @return the fact, or empty when none of those elements has one
   */
  private Optional<Fact> inherited(Rule<?> rule, Element element, Map<Element, Fact> given) {
    for (Element source : rule.inheritsFrom(element)) {
      if (code.contains(source) && given.containsKey(source)) {
        return Optional.of(given.get(source));
      }
      if (!code.contains(source) && under(source).contains(rule.getClass())
          && processed(rule, source) instanceof Outcome.Gives<?>(Fact fact)) {
        return Optional.of(fact);
      }
    }
    return Optional.empty();
  }

  /**
   * Processes an element by a rule, reading a {@link Violation} it throws as
   * the refusal it carries.
   *
   * @param rule    the rule
   * @param element the element
   * @return what follows
   */
  private static Outcome<?> processed(Rule<?> rule, Element element) {
    try {
      return rule.process(element);
    } catch (Violation violation) {
      return Outcome.refused(violation.reason());
    }
  }

  /**
   * Takes what each component of a rule asks for, at an element: a
   * {@link Relation} of every fact the rule it names gave, or what is
   * happening.
   *
   * @param type    the rule
   * @param element the element
   * @param event   what is happening, or empty as the code is read
   * @return what each component takes, in order
   * @throws IllegalStateException when a component names no rule and nothing
   *                               is happening, which
   *                               {@link Rule.TakesWhatIsGiven} refuses while
   *                               the SDK compiles
   */
  private List<Object> taken(Class<?> type, Element element, Optional<Event> event) {
    List<Object> values = new ArrayList<>();
    for (Component component : ((Type.Record) requires(type).about()).components()) {
      values.add(Require.Taken.by(component)
          .<Object>map(taken -> relation(load(taken.from())))
          .or(() -> event)
          .orElseThrow(() -> new IllegalStateException(String.format(
              "%s names no rule giving it, with @Require.", component.display()))));
    }
    return values;
  }

  /**
   * Returns every fact a rule gave, and those inherited from it.
   *
   * @param rule the rule
   * @return the relation, of no facts when the rule hasn't been interpreted
   */
  private Relation<?> relation(Class<?> rule) {
    return relations.getOrDefault(rule, Relation.none());
  }

  /**
   * Whether a component asks for an {@link Event}, which no rule gives.
   *
   * @param component the component
   * @return true when it does
   */
  private static boolean event(RecordComponent component) {
    return Event.class.isAssignableFrom(component.getType());
  }

  /**
   * Returns what a rule requires, read once.
   *
   * @param type the rule
   * @return what it requires
   */
  private Require.Required requires(Class<?> type) {
    return requires.computeIfAbsent(type, each -> Require.Required.by(Type.of(each)));
  }

  /**
   * Whether a rule says where it inherits from.
   *
   * @param rule the rule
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
   * Returns a type and its members, which rules run at: the type, then its
   * methods, fields, constructors and components.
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
    Set<Type> naming = new LinkedHashSet<>();
    List<Type> annotations = new ArrayList<>(element.annotated());
    if (element instanceof Type type && !(type instanceof Type.Annotation)) {
      type.lineage().stream().filter(each -> !(each instanceof Type.Annotation)).forEach(naming::add);
      given(type, naming);
      type.variables().forEach(variable -> annotations.addAll(variable.annotated()));
    }
    annotations.forEach(annotation -> {
      naming.add(annotation);
      naming.addAll(annotation.annotated());
    });
    Set<Class<?>> rules = new LinkedHashSet<>();
    Set<Type> seen = new LinkedHashSet<>();
    naming.forEach(each -> named(each, rules, seen));
    return rules;
  }

  /**
   * Adds the types a type gives each type variable carrying {@link Ruled}, of
   * its own or of a type it extends, with what those types extend, and what
   * they give in turn, so their rules run at it.
   *
   * @param type  the type
   * @param found the types found so far, which this adds to
   */
  private static void given(Type type, Set<Type> found) {
    type.lineage().stream()
        .flatMap(each -> each.variables().stream())
        .filter(variable -> variable.has(Ruled.class))
        .flatMap(variable -> type.given(variable).stream())
        .filter(Use.Declared.class::isInstance)
        .map(Use.Declared.class::cast)
        .map(Use.Declared::type)
        .flatMap(argument -> argument.lineage().stream())
        .filter(argument -> !(argument instanceof Type.Annotation) && found.add(argument))
        .toList()
        .forEach(argument -> given(argument, found));
  }

  /**
   * Adds the rules an annotation or type names, and those of each annotation
   * or type it names that is itself {@link Ruled @Ruled}.
   *
   * @param naming the annotation or type
   * @param rules  the rules found so far, which this adds to
   * @param seen   the annotations and types followed, so none is twice
   * @throws IllegalStateException when a value is neither a rule nor ruled
   */
  private static void named(Type naming, Set<Class<?>> rules, Set<Type> seen) {
    if (!seen.add(naming)) {
      return;
    }
    naming.annotation(Ruled.class).stream()
        .flatMap(ruled -> ruled.types("value").stream())
        .forEach(each -> {
          if (each.is(Rule.class)) {
            rules.add(load(each));
          } else if (each.has(Ruled.class)) {
            named(each, rules, seen);
          } else {
            throw new IllegalStateException(String.format("%s names %s in @Ruled, which is neither a rule nor ruled.",
                naming.qualified(), each.qualified()));
          }
        });
  }

  /**
   * Orders rules as they were found, moving each after those it requires that
   * are here to run.
   *
   * @param rules the rules
   * @return the rules, in the order they are interpreted
   * @throws IllegalStateException when rules require each other
   */
  private List<Class<?>> ordered(Set<Class<?>> rules) {
    Map<Class<?>, Set<Class<?>>> pending = new LinkedHashMap<>();
    rules.forEach(rule -> pending.put(rule, requires(rule).all().stream().<Class<?>>map(Ordinance::load)
        .collect(Collectors.toSet())));
    List<Class<?>> ordered = new ArrayList<>();
    while (!pending.isEmpty()) {
      Class<?> next = pending.entrySet().stream()
          .filter(entry -> entry.getValue().stream().noneMatch(pending::containsKey))
          .findFirst()
          .<Class<?>>map(Map.Entry::getKey)
          .orElseThrow(() -> new IllegalStateException(String.format("%s require each other through @Require.",
              pending.keySet().stream().map(Class::getName).collect(Collectors.joining(", ")))));
      pending.remove(next);
      ordered.add(next);
    }
    return ordered;
  }

  /**
   * Builds a record from what its components take.
   *
   * @param <Built> the record
   * @param type    the record's type
   * @param values  what each component takes, in order
   * @return the record
   * @throws IllegalStateException when it can't be built
   */
  private static <Built> Built build(Class<Built> type, List<Object> values) {
    try {
      return type.getDeclaredConstructor(Stream.of(type.getRecordComponents())
          .map(RecordComponent::getType)
          .toArray(Class<?>[]::new))
          .newInstance(values.toArray());
    } catch (InvocationTargetException exception) {
      if (exception.getCause() instanceof RuntimeException cause) {
        throw cause;
      }
      throw new IllegalStateException(String.format("%s can't be built.", type.getName()), exception);
    } catch (ReflectiveOperationException exception) {
      throw new IllegalStateException(String.format("%s can't be built.", type.getName()), exception);
    }
  }

  /**
   * Loads a rule, which the compiler knows only by name, since interpreting it
   * takes its class.
   *
   * @param rule the rule, as a reader sees it
   * @return the rule's record
   * @throws IllegalStateException when it can't be loaded, which every one of
   *                               the SDK's rules can
   */
  private static Class<?> load(Type rule) {
    if (rule.reflected().isPresent()) {
      return rule.reflected().get();
    }
    try {
      return Class.forName(rule.binary(), true, Rule.class.getClassLoader());
    } catch (ClassNotFoundException | LinkageError exception) {
      throw new IllegalStateException(String.format("%s can't be loaded as one of the SDK's rules.",
          rule.qualified()), exception);
    }
  }
}
