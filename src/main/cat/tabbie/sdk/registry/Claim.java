package cat.tabbie.sdk.registry;

import lombok.NonNull;

/**
 * A name a module claims for one of its types, declared by a runtime rule as
 * the registry loads the module, such as a registered type's identifier. The
 * registry holds every module's claims, and refuses every module claiming a
 * name another module claims too, among claims of one kind. What each claim
 * means, and how it is looked up, is its own.
 */
public interface Claim {

  /**
   * Returns the name it claims, which no claim of its kind from another
   * module may share.
   *
   * @return the name, such as {@code minecraft-java:base}
   */
  @NonNull
  String name();
}
