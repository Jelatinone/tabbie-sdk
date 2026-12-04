package cat.tabbie.sdk.moment;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks something the user calls by name, written with its project, as in
 * {@code tabbie:minecraft op jelatinone}. It sits on a public method of a
 * bundle, the record a {@link cat.tabbie.sdk.metatabbie.Parameter} returns,
 * and returns the bundle's replacement, which is kept as the parameter's
 * value: while the game runs, the parameter's change methods act on it, and
 * while it's stopped, the next start renders it. Its Javadoc is its help.
 *
 * <p>
 * Each of its arguments takes words: a string, a number, a boolean or an
 * enum, an {@code Optional} of one, which may be left out, or a {@code List}
 * of them, last, taking the rest. A single parameter needs no command, since
 * core sets any parameter by its key.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Command {

  /**
   * Returns the word the user calls it by.
   *
   * @return the word, or empty for the method's name in kebab case
   */
  String value() default "";
}
