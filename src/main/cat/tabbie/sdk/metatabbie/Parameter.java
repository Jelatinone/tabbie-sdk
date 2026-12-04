package cat.tabbie.sdk.metatabbie;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Set;

/**
 * Marks a value users set: a parameter. It sits on a default method that
 * takes nothing, of a shape whose file keeps keys, such as
 * {@link cat.tabbie.sdk.form.Properties}, of a distribution, or of a Collar
 * kind. The method's body gives the default; once the Cat is set, the method
 * answers its value instead, from the Collar, then the Coat, then the
 * default. In a file, the parameter is written under its key before each run
 * and read back on import; elsewhere it is kept on the Coat, or on each
 * Collar for a Collar kind's.
 *
 * <p>
 * A parameter is a string, a number, a boolean or an enum, a bundle, or a
 * list of those or of bundles, outside a file. A bundle is a record whose
 * fields each carry this annotation too, naming them, and are one of the
 * same types but a bundle; in a file, a bundle's fields are the file's keys,
 * and the bundle's own key groups them. A number may be bounded with
 * {@link #min()} and {@link #max()}, and a value outside them is refused.
 *
 * <p>
 * A type extending one with parameters changes a default by overriding the
 * method, without this annotation: the key and bounds stay the original's,
 * and a redefinition keeps its values with the original's.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.RECORD_COMPONENT})
public @interface Parameter {

  /**
   * The types a parameter, or a bundle's field, may be besides enums,
   * bundles and lists.
   */
  Set<Class<?>> TYPES = Set.of(String.class, boolean.class, Boolean.class, byte.class, Byte.class, short.class,
      Short.class, int.class, Integer.class, long.class, Long.class, float.class, Float.class, double.class,
      Double.class);

  /**
   * Returns the parameter's key: in a file, the key it is written under;
   * elsewhere, the name it is kept under.
   *
   * @return the key, such as {@code max-players}
   */
  String value();

  /**
   * Returns the lowest value a number may be.
   *
   * @return the lower bound, or negative infinity for none
   */
  double min() default Double.NEGATIVE_INFINITY;

  /**
   * Returns the highest value a number may be.
   *
   * @return the upper bound, or positive infinity for none
   */
  double max() default Double.POSITIVE_INFINITY;
}
