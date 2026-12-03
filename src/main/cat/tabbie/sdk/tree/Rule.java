package cat.tabbie.sdk.tree;



/**
 * What a place allows. A {@link Node} reports the rules declared at its
 * place, which core composes for the Cat. Rules compose: a place holds any set
 * of them, and an operation is allowed only when every permission it needs
 * holds there. A place declaring no permissions, or not declared at all,
 * follows the permissions of the place above it.
 */
public sealed interface Rule permits Rule.Permission {

  /**
   * An operation permitted at a place, and beneath it wherever nothing
   * declares other permissions.
   */
  enum Permission implements Rule {

    /**
     * Its content may be read.
     */
    READABLE,

    /**
     * An existing file may be changed.
     */
    EDITABLE,

    /**
     * It may be created, or content may be created beneath a directory.
     */
    CREATABLE,

    /**
     * It may be deleted, or managed content beneath a directory may be deleted.
     */
    DELETABLE
  }
}
