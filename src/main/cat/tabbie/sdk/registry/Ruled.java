package cat.tabbie.sdk.registry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Names the {@link Rule rules} of the annotation or type it sits on, in the
 * order they run. A declaration is under the rules of every annotation
 * written on it and its methods, and of every type it extends, of those
 * annotations' own annotations, and of the types it extends themselves: the
 * rules on {@code @Command} check every command, those on {@code @Hook} every
 * hook, and those on a type every type extending it.
 *
 * <p>
 * A value may name another annotation or type carrying {@code @Ruled}
 * instead of a rule: its rules are inherited, added where it is named, as
 * the kinds of shape inherit {@code @Shaped}'s with
 * {@code @Ruled(Shaped.class)}. One list may name rules and inherit others.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.ANNOTATION_TYPE, ElementType.TYPE})
public @interface Ruled {

  /**
   * Returns the rules, in the order they run, and what it inherits rules
   * from.
   *
   * @return each rule's record, or an annotation or type carrying
   *         {@code @Ruled} whose rules it inherits
   */
  Class<?>[] value();
}
