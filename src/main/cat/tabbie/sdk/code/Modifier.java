package cat.tabbie.sdk.code;

/**
 * A modifier of a type, a method, a constructor or a field, as source writes
 * it or the language implies it, such as an interface method's
 * {@code ABSTRACT}. They combine, so an element has a set of them. Each reader
 * gives the same set: the compiler's modifiers by name, and reflection's flags
 * with what it says beside them, such as a method being a default.
 */
public enum Modifier {

  PUBLIC,

  PROTECTED,

  PRIVATE,

  ABSTRACT,

  DEFAULT,

  STATIC,

  SEALED,

  NON_SEALED,

  FINAL,

  TRANSIENT,

  VOLATILE,

  SYNCHRONIZED,

  NATIVE,

  STRICTFP
}
