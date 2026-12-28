package cat.tabbie.sdk.target;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import lombok.NonNull;

/**
 * The versions of one line a declaration applies to, as the {@link Region}
 * its {@link Applies.Scope} holds for versions: every version, those from a
 * first version on, those before a version where they end, or those between
 * the two. Each kind holds only the versions it is bounded by, read in their
 * line, and places a version by the line's own order, so a snapshot falls
 * where its line puts it. Two kinds where one ends where the other begins
 * meet without sharing a version.
 *
 * <p>
 * Where two kinds meet, each says what they make: a first version within an
 * end is both, and the two share nothing once the first doesn't come before
 * the end.
 */
public sealed interface Bounded extends Region<Version<?>, Bounded>
    permits Bounded.None, Bounded.Lower, Bounded.Upper, Bounded.Both {

  /**
   * Whether a range within these bounds may end before a version: it comes
   * after their first version, and no later than their end.
   *
   * @param before the version a range would end before
   * @return true when it may
   */
  boolean allowsEndBefore(@NonNull Version<?> before);

  /**
   * Gives the versions from a first one up to one where they end, when the
   * first comes before the end.
   *
   * @param since  the first version within
   * @param before the first version no longer within
   * @return both bounds, or empty when no version lies between them
   */
  private static Optional<Bounded> range(Version<?> since, Version<?> before) {
    return since.order(before) < 0 ? Optional.of(new Both(since, before)) : Optional.empty();
  }

  /**
   * Gives the later of two first versions.
   *
   * @param nearer    the nearer bounds' first version
   * @param enclosing the enclosing bounds' first version
   * @return the later, the nearer's when they are equal in order
   */
  private static Version<?> later(Version<?> nearer, Version<?> enclosing) {
    return nearer.order(enclosing) >= 0 ? nearer : enclosing;
  }

  /**
   * Gives the earlier of two ends.
   *
   * @param nearer    the nearer bounds' end
   * @param enclosing the enclosing bounds' end
   * @return the earlier, the nearer's when they are equal in order
   */
  private static Version<?> earlier(Version<?> nearer, Version<?> enclosing) {
    return nearer.order(enclosing) <= 0 ? nearer : enclosing;
  }

  /**
   * No bounds: every version of every line.
   */
  record None() implements Bounded {

    @Override
    public boolean appliesTo(@NonNull Version<?> version) {
      return true;
    }

    @Override
    public boolean allowsEndBefore(@NonNull Version<?> before) {
      return true;
    }

    @Override
    public Optional<Bounded> within(@NonNull Bounded enclosing) {
      return Optional.of(enclosing);
    }

    @Override
    public boolean contains(@NonNull Bounded other) {
      return true;
    }

    @Override
    public List<Version<?>> outside(@NonNull Collection<Bounded> enclosing) {
      return List.of();
    }

    /**
     * Describes the bounds as a message names them.
     *
     * @return {@code every version}
     */
    @Override
    public String toString() {
      return "every version";
    }
  }

  /**
   * Every version from a first one on.
   *
   * @param since the first version within
   */
  record Lower(@NonNull Version<?> since) implements Bounded {

    @Override
    public boolean appliesTo(@NonNull Version<?> version) {
      return since.order(version) <= 0;
    }

    @Override
    public boolean allowsEndBefore(@NonNull Version<?> before) {
      return since.order(before) < 0;
    }

    @Override
    public Optional<Bounded> within(@NonNull Bounded enclosing) {
      return switch (enclosing) {
        case None _ -> Optional.of(this);
        case Lower lower -> Optional.of(new Lower(later(since, lower.since())));
        case Upper upper -> range(since, upper.before());
        case Both both -> range(later(since, both.since()), both.before());
      };
    }

    @Override
    public boolean contains(@NonNull Bounded other) {
      return switch (other) {
        case None _,Upper _ -> false;
        case Lower lower -> since.order(lower.since()) <= 0;
        case Both both -> since.order(both.since()) <= 0;
      };
    }

    @Override
    public List<Version<?>> outside(@NonNull Collection<Bounded> enclosing) {
      return enclosing.stream().anyMatch(each -> each.appliesTo(since)) ? List.of() : List.of(since);
    }

    /**
     * Describes the bounds as a message names them.
     *
     * @return such as {@code 2.1 onwards}
     */
    @Override
    public String toString() {
      return String.format("%s onwards", since.id());
    }
  }

  /**
   * Every version before one where they end.
   *
   * @param before the first version no longer within
   */
  record Upper(@NonNull Version<?> before) implements Bounded {

    @Override
    public boolean appliesTo(@NonNull Version<?> version) {
      return version.order(before) < 0;
    }

    @Override
    public boolean allowsEndBefore(@NonNull Version<?> end) {
      return end.order(before) <= 0;
    }

    @Override
    public Optional<Bounded> within(@NonNull Bounded enclosing) {
      return switch (enclosing) {
        case None _ -> Optional.of(this);
        case Lower lower -> range(lower.since(), before);
        case Upper upper -> Optional.of(new Upper(earlier(before, upper.before())));
        case Both both -> range(both.since(), earlier(before, both.before()));
      };
    }

    @Override
    public boolean contains(@NonNull Bounded other) {
      return switch (other) {
        case None _,Lower _ -> false;
        case Upper upper -> upper.before().order(before) <= 0;
        case Both both -> both.before().order(before) <= 0;
      };
    }

    @Override
    public List<Version<?>> outside(@NonNull Collection<Bounded> enclosing) {
      return enclosing.stream().anyMatch(each -> each.allowsEndBefore(before)) ? List.of() : List.of(before);
    }

    /**
     * Describes the bounds as a message names them.
     *
     * @return such as {@code below 2.4}
     */
    @Override
    public String toString() {
      return String.format("below %s", before.id());
    }
  }

  /**
   * Every version from a first one up to, but not including, one where they
   * end.
   *
   * @param since  the first version within
   * @param before the first version no longer within
   */
  record Both(@NonNull Version<?> since, @NonNull Version<?> before) implements Bounded {

    /**
     * Checks the first version comes before the end.
     *
     * @throws IllegalArgumentException when {@code since} doesn't come before
     *                                  {@code before}, or they are versions
     *                                  of different lines
     */
    public Both {
      if (since.order(before) >= 0) {
        throw new IllegalArgumentException(String.format("%s doesn't come before %s.", since.id(), before.id()));
      }
    }

    @Override
    public boolean appliesTo(@NonNull Version<?> version) {
      return since.order(version) <= 0 && version.order(before) < 0;
    }

    @Override
    public boolean allowsEndBefore(@NonNull Version<?> end) {
      return since.order(end) < 0 && end.order(before) <= 0;
    }

    @Override
    public Optional<Bounded> within(@NonNull Bounded enclosing) {
      return switch (enclosing) {
        case None _ -> Optional.of(this);
        case Lower lower -> range(later(since, lower.since()), before);
        case Upper upper -> range(since, earlier(before, upper.before()));
        case Both both -> range(later(since, both.since()), earlier(before, both.before()));
      };
    }

    @Override
    public boolean contains(@NonNull Bounded other) {
      return switch (other) {
        case None _,Lower _,Upper _ -> false;
        case Both both -> since.order(both.since()) <= 0 && both.before().order(before) <= 0;
      };
    }

    @Override
    public List<Version<?>> outside(@NonNull Collection<Bounded> enclosing) {
      return Stream.concat(
          Stream.of(since).filter(bound -> enclosing.stream().noneMatch(each -> each.appliesTo(bound))),
          Stream.of(before).filter(bound -> enclosing.stream().noneMatch(each -> each.allowsEndBefore(bound))))
          .toList();
    }

    /**
     * Describes the bounds as a message names them.
     *
     * @return such as {@code 2.1 up to 2.4}
     */
    @Override
    public String toString() {
      return String.format("%s up to %s", since.id(), before.id());
    }
  }
}
