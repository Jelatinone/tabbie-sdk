package cat.tabbie.sdk.metatabbie;

/**
 * What a Cat wears that carries settings. The root Coat is a distribution's
 * own: the {@link Metatabbie.Parameter parameters} declared in it. A
 * {@link Collar} is a Coat that also holds a save. A distribution says what
 * it wears besides its own settings with an {@link Outfit}.
 */
public interface Coat {

  /**
   * What a distribution wears besides its own settings, as a record declared
   * in the distribution. Each component's name is its key, and its type is a
   * Collar kind, or an {@code Optional} or {@code List} of one, saying how
   * many it wears. The first component is the main one. A distribution whose
   * sides wear differently declares one for each, with
   * {@code @Applies(environments)}, and a distribution declaring none wears
   * what the nearest distribution it extends wears.
   */
  interface Outfit {
  }
}
