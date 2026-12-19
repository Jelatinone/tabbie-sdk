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

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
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
 * rule runs at each element it is named for, and, where it requires a fact an
 * element {@link Rule#inheritsFrom(Element) inherits}, at that element too. An
 * element is under the rules named with {@link Ruled @Ruled} by each
 * annotation written on it, and by what those annotations carry; a type is
 * under those it and each type it extends name.
 *
 * <p>
 * No rule asks another for anything. What a rule needs is complete before it
 * is interpreted, so nothing is worked out twice, and all there is to keep is
 * what the rules gave and refused. A rule asking for a {@link Moment} waits for
 * it to happen.
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public final class Ordinance {

  Set<Element> code;

  Map<Class<?>, Set<Element>> named;

  Map<Class<?>, List<Given>> given = new HashMap<>();

  Set<Refused> refused = new LinkedHashSet<>();

  /**
   * A fact, and the element it was given at, or inherited by.
   *
   * @param at        the element
   * @param fact      the fact
   * @param inherited whether the element inherits it
   */
  private record Given(Element at, Fact fact, boolean inherited) {
  }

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
   * Gathers facts into a record of them, as something outside the rules asks
   * for them: each component names the rule giving it with
   * {@link Require @Require}, as a rule's does. There is a record for each
   * element with every fact it must have.
   *
   * @param <Joined> the record
   * @param type     the record's type, which this package can build
   * @return the records, in the order their first fact was given
   * @throws IllegalArgumentException when no component takes a fact as it is,
   *                                  so nothing says what each record is about
   */
  public <Joined extends Record> List<Joined> join(@NonNull Class<Joined> type) {
    Class<?> first = Stream.of(type.getRecordComponents())
        .filter(Ordinance::single)
        .findFirst()
        .<Class<?>>map(Ordinance::source)
        .orElseThrow(() -> new IllegalArgumentException(String.format(
            "%s takes a fact as it is, which says what each record is about.", type.getName())));
    return given.getOrDefault(first, List.of()).stream()
        .flatMap(each -> taken(type, each.at(), Optional.empty()).stream())
        .map(values -> build(type, values))
        .toList();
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
   * @param moment what is happening
   * @return the refusals, in the order the rules are interpreted, empty when
   *         none refuses
   */
  public List<Refused> judge(@NonNull Moment moment) {
    Element about = moment.about();
    if (!code.contains(about)) {
      return compile(List.of(about.around().getFirst())).judge(moment);
    }
    List<Refused> judged = new ArrayList<>();
    for (Class<?> rule : named.keySet()) {
      boolean asks = Stream.of(rule.getRecordComponents())
          .anyMatch(component -> moment(component) && component.getType().isInstance(moment));
      List<Refused> sofar = Stream.concat(refused.stream(), judged.stream()).toList();
      if (asks && interpretableAt(rule, about, sofar)
          && processed((Rule<?>) build(rule, taken(rule, about, Optional.of(moment))
              .orElseThrow()), about) instanceof Outcome.Refuses<?>(Reason reason)) {
        judged.add(new Refused(about, rule, reason));
      }
    }
    return judged;
  }

  /**
   * Interprets the rules of one kind, each once, at every element it is
   * {@link #interpretableAt interpretable at}, then judges each {@link Moment}
   * they gave. A rule asking for a moment is left for {@link #judge(Moment)}.
   *
   * @param kind the kind, {@link Rule.Compile} or {@link Rule.Runtime}
   */
  private void interpret(Class<?> kind) {
    List<Given> happening = new ArrayList<>();
    named.forEach((rule, elements) -> {
      if (!kind.isAssignableFrom(rule) || Stream.of(rule.getRecordComponents()).anyMatch(Ordinance::moment)) {
        return;
      }
      List<Given> facts = new ArrayList<>();
      for (Element element : code) {
        if (!interpretableAt(rule, element, refused)) {
          continue;
        }
        switch (processed((Rule<?>) build(rule, taken(rule, element, Optional.empty()).orElseThrow()), element)) {
          case Outcome.Holds<?> _ -> {
          }
          case Outcome.Gives<?>(List<? extends Fact> gives) -> gives.forEach(fact -> facts.add(new Given(element, fact,
              false)));
          case Outcome.Refuses<?>(Reason reason) -> refused.add(new Refused(element, rule, reason));
        }
      }
      given.put(rule, facts);
      if (inherits(rule)) {
        Rule<?> inheriting = (Rule<?>) build(rule, List.of());
        facts.addAll(code.stream()
            .filter(element -> !elements.contains(element))
            .flatMap(element -> inherited(inheriting, element).stream())
            .toList());
      }
      facts.stream().filter(each -> each.fact() instanceof Moment).forEach(happening::add);
    });
    happening.forEach(each -> judge((Moment) each.fact())
        .forEach(judged -> refused.add(new Refused(each.at(), judged.rule(), judged.reason()))));
  }

  /**
   * Whether a rule is interpretable at an element: it is named there, or
   * requires a fact the element inherits; each fact it can't do without is
   * there; and each rule it requires is interpretable there too, and didn't
   * refuse.
   *
   * @param rule    the rule
   * @param element the element
   * @param refused what was refused so far
   * @return true when it is
   */
  private boolean interpretableAt(Class<?> rule, Element element, Collection<Refused> refused) {
    List<Optional<Given>> facts = Stream.of(rule.getRecordComponents())
        .filter(Ordinance::single)
        .map(component -> at(source(component), element))
        .toList();
    boolean placed = named.getOrDefault(rule, Set.of()).contains(element)
        || facts.stream().flatMap(Optional::stream).anyMatch(Given::inherited);
    return placed && facts.stream().allMatch(Optional::isPresent)
        && gates(rule).allMatch(gate -> interpretableAt(gate, element, refused)
            && refused.stream().noneMatch(each -> each.rule() == gate && each.about().equals(element)));
  }

  /**
   * Finds the fact an element inherits from a rule not named at it: that of the
   * first element the rule names with one. An element outside what was read,
   * such as another module's while this one compiles, is processed for it.
   *
   * @param rule    the rule, which requires nothing
   * @param element the element
   * @return the fact, or empty when none of those elements has one
   */
  private Optional<Given> inherited(Rule<?> rule, Element element) {
    for (Element source : rule.inheritsFrom(element)) {
      Optional<Fact> fact = Optional.empty();
      if (code.contains(source)) {
        fact = at(rule.getClass(), source).map(Given::fact);
      } else if (under(source).contains(rule.getClass())
          && processed(rule, source) instanceof Outcome.Gives<?>(List<? extends Fact> gives)) {
        fact = gives.stream().<Fact>map(each -> each).findFirst();
      }
      if (fact.isPresent()) {
        return Optional.of(new Given(element, fact.get(), true));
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
   * Takes what each component of a record asks for, at an element.
   *
   * @param type    the record
   * @param element the element
   * @param moment  what is happening, or empty as the code is read
   * @return what each component takes, in order, or empty when a fact it
   *         can't do without isn't there
   */
  private Optional<List<Object>> taken(Class<?> type, Element element, Optional<Moment> moment) {
    List<Object> values = new ArrayList<>();
    for (RecordComponent component : type.getRecordComponents()) {
      if (moment(component)) {
        values.add(moment.orElseThrow());
        continue;
      }
      Optional<Fact> fact = at(source(component), element).map(Given::fact);
      if (component.getType() == Relation.class) {
        values.add(relation(source(component)));
      } else if (component.getType() == Optional.class) {
        values.add(fact);
      } else if (fact.isPresent()) {
        values.add(fact.get());
      } else {
        return Optional.empty();
      }
    }
    return Optional.of(values);
  }

  /**
   * Finds the fact a rule gave at an element, or that the element inherits.
   *
   * @param rule    the rule
   * @param element the element
   * @return the fact, or empty when there is none
   */
  private Optional<Given> at(Class<?> rule, Element element) {
    return given.getOrDefault(rule, List.of()).stream().filter(each -> each.at().equals(element)).findFirst();
  }

  /**
   * Gathers every fact a rule gave, those inherited left out, since each is
   * one of them.
   *
   * @param rule the rule
   * @return the facts, each once
   */
  private Relation<?> relation(Class<?> rule) {
    return new Relation<>(given.getOrDefault(rule, List.of()).stream()
        .filter(each -> !each.inherited())
        .map(Given::fact)
        .distinct()
        .toList());
  }

  /**
   * Whether a component takes a fact as it is, so a record is nothing without
   * it.
   *
   * @param component the component
   * @return true when it isn't an {@code Optional}, a {@link Relation} or a
   *         {@link Moment}
   */
  private static boolean single(RecordComponent component) {
    return component.getType() != Optional.class && component.getType() != Relation.class && !moment(component);
  }

  /**
   * Whether a component asks for a {@link Moment}, which no rule gives.
   *
   * @param component the component
   * @return true when it does
   */
  private static boolean moment(RecordComponent component) {
    return Moment.class.isAssignableFrom(component.getType());
  }

  /**
   * Returns the rule a component names as giving its fact.
   *
   * @param component the component
   * @return the rule
   * @throws IllegalStateException when it names none, which
   *                               {@link Require.TakesWhatIsGiven} refuses
   *                               while the SDK compiles
   */
  private static Class<?> source(RecordComponent component) {
    return Optional.ofNullable(component.getAnnotation(Require.class))
        .<Class<?>>map(require -> require.value()[0])
        .orElseThrow(() -> new IllegalStateException(String.format("%s.%s names no rule giving it, with @Require.",
            component.getDeclaringRecord().getName(), component.getName())));
  }

  /**
   * Streams the rules a rule requires on itself.
   *
   * @param rule the rule
   * @return the rules
   */
  private static Stream<Class<?>> gates(Class<?> rule) {
    return Stream.ofNullable(rule.getAnnotation(Require.class)).flatMap(require -> Stream.of(require.value()));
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
    if (element instanceof Type type && !(type instanceof Type.Annotation)) {
      type.lineage().stream().filter(each -> !(each instanceof Type.Annotation)).forEach(naming::add);
    }
    element.annotated().forEach(annotation -> {
      naming.add(annotation);
      naming.addAll(annotation.annotated());
    });
    Set<Class<?>> rules = new LinkedHashSet<>();
    Set<Type> seen = new LinkedHashSet<>();
    naming.forEach(each -> named(each, rules, seen));
    return rules;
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
  private static List<Class<?>> ordered(Set<Class<?>> rules) {
    Map<Class<?>, Set<Class<?>>> pending = new LinkedHashMap<>();
    rules.forEach(rule -> pending.put(rule, Stream.concat(gates(rule), Stream.of(rule.getRecordComponents())
        .filter(component -> !moment(component))
        .<Class<?>>map(Ordinance::source))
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
