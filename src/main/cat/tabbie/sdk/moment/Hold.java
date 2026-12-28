package cat.tabbie.sdk.moment;

import java.util.Optional;
import java.util.Set;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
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
 * each {@link At} at the hold, in order, what the one before returned, the
 * first an {@link Unsaid}, such as one typing Java's {@code save-off} and
 * {@code save-all flush}, and copies what the last one returns says is safe,
 * as its {@link Held}; then it resumes the Cat with a {@link Resume}. A hold
 * with nothing held is refused, and a Cat is then copied only while stopped.
 *
 * <p>
 * Every {@code At} at a hold has one at a resume wherever it applies, as
 * {@link Resumed} says.
 */
@Ruled({Moment.Refusable.class, Hold.Resumed.class})
public sealed interface Hold extends Call permits Hold.Unsaid, Hold.Held {

  /**
   * A hold saying nothing is safe to copy yet, as core hands the first
   * {@code At} the hold.
   */
  record Unsaid() implements Hold {
  }

  /**
   * What a hold says is safe to copy.
   */
  sealed interface Held extends Hold permits Held.Everything {

    /**
     * Every file of the Cat, as it stands while saving is held.
     */
    record Everything() implements Held {
    }
  }

  /**
   * Each {@link At} at a hold has an {@code At} at a {@link Resume} applying to
   * every Cat it does: applying at least as widely, as
   * {@link Applies.Under} reads where each applies, each part of a scope the
   * hold applies to within one the resume does, versions by their order. The
   * resume may come from any module, so this waits until every module is
   * loaded.
   *
   * @param ats    the call each {@code At} takes
   * @param unders where each {@code At} applies
   */
  record Resumed(
      @Require(At.Takes.class) @NonNull Relation<Moment.Taking> ats,
      @Require(Applies.ReadsUnder.class) @NonNull Relation<Applies.Under> unders)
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
      Set<Applies.Scope> wide = scopes(resuming);
      return scopes(holding).stream()
          .allMatch(scope -> wide.stream().anyMatch(each -> each.contains(scope)));
    }

    /**
     * Returns where an {@code At} applies.
     *
     * @param at the {@code At}
     * @return the scopes, empty when it applies nowhere
     */
    private Set<Applies.Scope> scopes(Type at) {
      return unders.about(at).map(Applies.Under::scopes).orElse(Set.of());
    }
  }
}
