package cat.tabbie.sdk.rule;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Element;
import lombok.NonNull;

/**
 * Every fact one rule gave, one at each element, complete: whatever takes one
 * runs after that rule. It is how a rule takes what another worked out, about
 * any element, and narrows it until it has what it needs, such as the fact
 * {@link #about(Element) about} the element it judges, or whether another type
 * has the same identifier.
 *
 * <p>
 * Its operations are shaped like a {@link Stream}'s. An intermediate
 * operation narrows it and gives another relation, so it stays a set of facts
 * for as long as it can; a terminal operation reduces it to one fact, which
 * may not be there, a count, or a stream of its facts for anything else.
 * Unlike a stream, it is a value: worked out once and handed to every rule at
 * every element, so nothing consumes it.
 *
 * <p>
 * A fact is kept at the element the rule processed, which may not be the one
 * it is about: a parameter's method keeps what the type declaring it keeps.
 * So one fact may be at several elements. An element may also inherit a fact
 * given at another, as {@link Rule#inheritsFrom(Element)} says. Looking at an
 * element finds the fact there, by {@link #about(Element)},
 * {@link #within(List)} or {@link #inherits(Element)}; counting and reading
 * every fact sees each once, where it was given.
 *
 * <p>
 * It covers what is being read and nothing else. While a module compiles that
 * is the module alone, so a compile rule concludes only from the facts that
 * are there; one concluding from a fact's absence is a runtime rule, which
 * runs where every module is read.
 *
 * @param <Held>    the kind of fact
 * @param given     the fact given at each element, in the order they were
 *                  given
 * @param inherited the fact each element inherits, given at another
 */
public record Relation<Held extends Fact>(@NonNull Map<Element, Held> given, @NonNull Map<Element, Held> inherited) {

  /**
   * Copies where each fact is, keeping the order they were given in.
   */
  public Relation {
    given = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(given));
    inherited = Map.copyOf(inherited);
  }

  /**
   * Makes a relation of no facts.
   *
   * @param <Held> the kind of fact
   * @return the relation
   */
  public static <Held extends Fact> Relation<Held> none() {
    return new Relation<>(Map.of(), Map.of());
  }

  /**
   * Keeps the facts passing a test. This is an intermediate operation.
   *
   * @param test the test
   * @return the facts passing it, at the elements they are at
   */
  public Relation<Held> filter(@NonNull Predicate<? super Held> test) {
    return new Relation<>(kept(given, (element, fact) -> test.test(fact)),
        kept(inherited, (element, fact) -> test.test(fact)));
  }

  /**
   * Keeps the facts at some elements, given or inherited there. This is an
   * intermediate operation.
   *
   * @param elements the elements, in the order the facts are kept in
   * @return the facts at them, in their order
   */
  public Relation<Held> within(@NonNull List<? extends Element> elements) {
    Map<Element, Held> found = new LinkedHashMap<>();
    elements.stream()
        .filter(given::containsKey)
        .forEach(element -> found.putIfAbsent(element, given.get(element)));
    return new Relation<>(found, kept(inherited, (element, fact) -> elements.contains(element)));
  }

  /**
   * Leaves out the fact at one element, whatever it is about. This is an
   * intermediate operation.
   *
   * @param element the element
   * @return the facts at every other element
   */
  public Relation<Held> except(@NonNull Element element) {
    return new Relation<>(kept(given, (each, fact) -> !each.equals(element)),
        kept(inherited, (each, fact) -> !each.equals(element)));
  }

  /**
   * Keeps the facts at the nearest elements that have any, level by level, as
   * when a type takes what the nearest type it extends says. This is an
   * intermediate operation.
   *
   * @param levels the elements at each level, nearest first
   * @return the facts given at the first level with any, several when several
   *         are equally near, none when no level has one
   * @apiNote derived from {@link #within(List)}
   */
  public Relation<Held> nearest(@NonNull List<? extends List<? extends Element>> levels) {
    return levels.stream()
        .map(this::within)
        .filter(level -> !level.isEmpty())
        .findFirst()
        .orElseGet(Relation::none);
  }

  /**
   * Finds the fact at an element. This is a terminal operation.
   *
   * @param element the element
   * @return the fact given there, or else the one it inherits; empty when it
   *         has neither
   */
  public Optional<Held> about(@NonNull Element element) {
    return Optional.ofNullable(given.get(element)).or(() -> Optional.ofNullable(inherited.get(element)));
  }

  /**
   * Whether an element inherits its fact, given at another. This is a terminal
   * operation.
   *
   * @param element the element
   * @return true when it does
   */
  public boolean inherits(@NonNull Element element) {
    return inherited.containsKey(element);
  }

  /**
   * Finds the first fact given. This is a terminal operation.
   *
   * @return the fact, or empty when there is none
   * @apiNote derived from {@link #stream()}
   */
  public Optional<Held> findFirst() {
    return stream().findFirst();
  }

  /**
   * Counts the facts given, each once. This is a terminal operation.
   *
   * @return how many
   * @apiNote derived from {@link #stream()}
   */
  public long count() {
    return stream().count();
  }

  /**
   * Whether no fact was given. This is a terminal operation.
   *
   * @return true when there is none
   */
  public boolean isEmpty() {
    return given.isEmpty();
  }

  /**
   * Streams the facts given, each once, for anything else. This is a terminal
   * operation.
   *
   * @return the facts, in the order they were first given
   */
  public Stream<Held> stream() {
    return given.values().stream().distinct();
  }

  /**
   * Keeps the facts at the elements passing a test, in their order.
   *
   * @param <Held> the kind of fact
   * @param facts  the fact at each element
   * @param test   the test, of each element and its fact
   * @return the facts kept
   */
  private static <Held extends Fact> Map<Element, Held> kept(Map<Element, Held> facts,
      BiPredicate<Element, Held> test) {
    Map<Element, Held> kept = new LinkedHashMap<>();
    facts.forEach((element, fact) -> {
      if (test.test(element, fact)) {
        kept.put(element, fact);
      }
    });
    return kept;
  }
}
