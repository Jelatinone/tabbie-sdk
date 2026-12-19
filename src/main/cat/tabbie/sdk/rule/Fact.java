package cat.tabbie.sdk.rule;

import cat.tabbie.sdk.code.Element;
import lombok.NonNull;

/**
 * Something a {@link Rule} worked out about an element of the code, for other
 * rules to read. What an element says itself, such as its annotations, is read
 * from the element; a fact is what follows from that.
 *
 * <p>
 * A fact holds what it is about and what is true of it, linked to the
 * elements themselves rather than to their names. What it means for something
 * else is that other thing's rule to say.
 */
public interface Fact {

  /**
   * Returns the element it is about.
   *
   * @return the element
   */
  @NonNull
  Element about();
}
