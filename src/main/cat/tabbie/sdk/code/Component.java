package cat.tabbie.sdk.code;

import java.lang.reflect.RecordComponent;
import java.util.Optional;

import lombok.NonNull;

/**
 * A record's component, with the annotations written on it. Its parent is
 * its record, and it has no flags.
 */
public sealed interface Component extends Element permits Compile.OfComponent, Runtime.OfComponent {

  /**
   * Returns its type, as written.
   *
   * @return the type
   */
  @NonNull
  Use type();

  /**
   * Returns the component, as loaded.
   *
   * @return the component, or empty while its module compiles
   */
  @NonNull
  Optional<RecordComponent> reflected();
}
