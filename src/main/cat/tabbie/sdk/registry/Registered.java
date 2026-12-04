package cat.tabbie.sdk.registry;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;


/**
 * Registers a type with tabbie, as a type of the kind it extends: a
 * {@link cat.tabbie.sdk.distribution.Distribution distribution}, a
 * {@link cat.tabbie.sdk.metatabbie.Collar Collar} kind or a content
 * {@link cat.tabbie.sdk.content.Artifact family}. Registering is how a module
 * tells tabbie what it adds. While the module compiles, its registered types
 * are listed in its {@link Registration} index; the registry reads what each
 * type is from this annotation, and from its kind, when it loads the module,
 * with every type nested in it.
 *
 * <p>
 * A distribution is registered by its identifier, such as
 * {@code minecraft-java:paper}, and a type every distribution of a kind
 * extends, such as {@code minecraft-java:launcher} for every Java mod loader,
 * is registered the same way, so a declaration can name all of them at once.
 * Names nest as the types do: a distribution goes by its own identifier and by
 * that of every registered type it extends. A Collar kind is registered by
 * its identifier too, such as {@code minecraft-java:world}, which keys the
 * parameters each Collar keeps.
 *
 * <p>
 * The names users see come from {@link #shown()}: the singular and the plural,
 * or the singular alone, used for both. With none given, the type's simple
 * name split at its capitals is used for both, so {@code ServerProperties} is
 * shown as "Server Properties". No plural is ever derived.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Registered {

  /**
   * Returns the identifier a distribution or a Collar kind is registered by,
   * such as {@code minecraft-java:paper}, in the form
   * {@link cat.tabbie.sdk.catalog.Identity#parse(String)} parses. A family
   * names none.
   *
   * @return the identifier, or empty for a family
   */
  String value() default "";

  /**
   * Returns the names users see: the singular and the plural, or the
   * singular alone, used for both, such as {@code {"World", "Worlds"}}.
   *
   * @return one or two names, or none to show the simple name split at its
   *         capitals
   */
  String[] shown() default {};
}
