package cat.tabbie.sdk.moment;

import cat.tabbie.sdk.rule.Event;
import lombok.NonNull;

/**
 * A value about to be given to an element, which a rule asking for it may
 * refuse, such as a bound: a parameter's new value, as its
 * {@link Change}, or a word users give a command, as a
 * {@link Command.Word}. One rule judges both, since each says the value it
 * gives.
 *
 * @param <Value> the value's type
 */
public sealed interface Given<Value> extends Event permits Change, Command.Word {

  /**
   * Returns the value about to be given.
   *
   * @return the value
   */
  @NonNull
  Value value();
}
