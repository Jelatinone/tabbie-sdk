package cat.tabbie.sdk.rule;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

import cat.tabbie.sdk.code.Element;
import lombok.NonNull;

/**
 * Every fact one rule gave, complete: whatever takes one runs after that rule.
 * A rule takes one when what it says of an element depends on others, such as
 * whether another type has the same identifier.
 *
 * <p>
 * It covers what is being read and nothing else. While a module compiles that
 * is the module alone, so a compile rule concludes only from the facts that
 * are there; one concluding from a fact's absence is a runtime rule, which
 * runs where every module is read.
 *
 * @param <Held> the kind of fact
 * @param facts  the facts, each once, in the order they were given
 */
public record Relation<Held extends Fact>(@NonNull List<Held> facts) {

  /**
   * Copies the facts.
   */
  public Relation {
    facts = List.copyOf(facts);
  }

  /**
   * Streams the facts.
   *
   * @return the facts, in the order they were given
   */
  public Stream<Held> stream() {
    return facts.stream();
  }

  /**
   * Finds the fact about an element.
   *
   * @param element the element
   * @return the fact, the first when there are several, or empty when none is
   *         about it
   */
  public Optional<Held> about(@NonNull Element element) {
    return facts.stream().filter(fact -> fact.about().equals(element)).findFirst();
  }

  /**
   * Finds the facts about the nearest elements that have any, level by level,
   * as when a type takes what the nearest type it extends says.
   *
   * @param levels the elements at each level, nearest first
   * @return the facts at the first level with any, more than one when several
   *         are equally near, empty when no level has one
   */
  public List<Held> nearest(@NonNull List<? extends Collection<? extends Element>> levels) {
    return levels.stream()
        .map(level -> facts.stream().filter(fact -> level.contains(fact.about())).toList())
        .filter(found -> !found.isEmpty())
        .findFirst()
        .orElse(List.of());
  }

  /**
   * Keeps the facts passing a test.
   *
   * @param test the test
   * @return the facts passing it
   */
  public Relation<Held> where(@NonNull Predicate<? super Held> test) {
    return new Relation<>(facts.stream().filter(test).toList());
  }
}
