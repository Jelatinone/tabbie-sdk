package cat.tabbie.sdk.registry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Names the {@link Rule} of the annotation or type it sits on. A declaration
 * is under the rules of every annotation written on it, its methods, and the
 * types it extends, of those annotations' own annotations, and of the types
 * it extends themselves: a rule on {@code @Command} checks every command, one
 * on {@code @Hook} every hook, and one on a type every type extending it.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.ANNOTATION_TYPE, ElementType.TYPE})
public @interface Ruled {

  /**
   * Returns the rule.
   *
   * @return the rule's class, a top-level one with a public constructor
   *         taking nothing
   */
  Class<? extends Rule> value();
}
