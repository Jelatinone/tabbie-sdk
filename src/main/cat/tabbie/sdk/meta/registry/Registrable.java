package cat.tabbie.sdk.meta.registry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import cat.tabbie.sdk.registry.Registered;

/**
 * Marks a registrable kind: a base contract whose subtypes a module registers
 * with {@link Registered}, such as distributions or content families, and
 * says how they register. The processors and the registry learn what a
 * registered type is from the kind it is a type of, so neither names any kind,
 * and a new kind is only a contract carrying this annotation.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Registrable {

  /**
   * Returns how the kind's types register.
   *
   * @return how they register
   */
  As value();

  /**
   * How the types of a registrable kind register: what the registry keeps for
   * each, and what the processors let each be.
   */
  enum As {

    /**
     * As types: each registered type of the kind is registered itself, as
     * distributions and content families are.
     */
    TYPES
  }
}
