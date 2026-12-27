package cat.tabbie.sdk.moment;

import java.util.Optional;
import java.util.Set;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.target.Applies;
import lombok.NonNull;

/**
 * Holds a running Cat's saving, so its files can be copied whole. Core hands
 * it, empty, to each {@link At} at the hold, such as one typing Java's
 * {@code save-off} and {@code save-all flush}, and copies what the last one
 * returns says is safe, as {@link Held}; then it resumes the Cat with a
 * {@link Resume}. A hold with nothing held is refused, and a Cat is then
 * copied only while stopped.
 *
 * <p>
 * Every {@code At} at a hold has one at a resume wherever it applies, as
 * {@link Resumed} says.
 *
 * @param held what is safe to copy, empty until an {@code At} says
 */
@Ruled({Moment.Refusable.class, Hold.Resumed.class})
public record Hold(@NonNull Optional<Held> held) implements Call {

  /**
   * Holds with nothing said yet, as core hands the first {@code At} the hold.
   */
  public Hold() {
    this(Optional.empty());
  }

  /**
   * Says what is safe to copy.
   *
   * @param held what is held
   * @return the hold, holding it
   */
  public Hold withHeld(@NonNull Held held) {
    return new Hold(Optional.of(held));
  }

  /**
   * What a hold says is safe to copy.
   */
  public sealed interface Held permits Held.Everything {

    /**
     * Every file of the Cat, as it stands while saving is held.
     */
    record Everything() implements Held {
    }
  }

  /**
   * Each {@link At} at a hold has an {@code At} at a {@link Resume} applying to
   * every Cat it does: applying at least as widely, as
   * {@link Applies.Under} reads where each applies. The resume may come from
   * any module, so this waits until every module is loaded.
   *
   * @param ats    the call each {@code At} takes
   * @param unders where each {@code At} applies
   * @param named  every registered type
   * @param names  every name each distribution goes by
   */
  public record Resumed(
      @Require(At.Takes.class) @NonNull Relation<Moment.Taking> ats,
      @Require(Applies.ReadsUnder.class) @NonNull Relation<Applies.Under> unders,
      @Require(Registered.NamesIdentifier.class) @NonNull Relation<Registered.Named> named,
      @Require(Distribution.GoesBy.class) @NonNull Relation<Distribution.Names> names)
      implements Rule.Runtime.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      Optional<Moment.Taking> hold = ats.about(element).filter(taking -> taking.takes(Hold.class));
      if (hold.isEmpty()) {
        return Outcome.holds();
      }
      Type holding = hold.get().about();
      return ats.stream()
          .filter(taking -> taking.takes(Resume.class))
          .anyMatch(resuming -> covers(resuming.about(), holding))
              ? Outcome.holds()
              : Outcome.refused(Reason.Declaration.of(Resumed.class, holding.display(),
                  "%s holds the Cat's saving, but no At<Resume> resumes it wherever it applies.")
                  .withFix(new Fix.Help("""
                      Add an At<Resume> extending the same distribution, or one it extends, and applying at least \
                      as widely.""")));
    }

    /**
     * Whether a resume applies to every Cat a hold does.
     *
     * @param resuming the {@code At} at the resume
     * @param holding  the {@code At} at the hold
     * @return true when it does
     */
    private boolean covers(Type resuming, Type holding) {
      Set<Applies.Region> wide = regions(resuming);
      return regions(holding).stream()
          .allMatch(region -> wide.stream().anyMatch(each -> each.contains(region,
              id -> Applies.NamesRegisteredDistributions.goesBy(id, named, names))));
    }

    /**
     * Returns where an {@code At} applies.
     *
     * @param at the {@code At}
     * @return the regions, empty when it applies nowhere
     */
    private Set<Applies.Region> regions(Type at) {
      return unders.about(at).map(Applies.Under::regions).orElse(Set.of());
    }
  }
}
