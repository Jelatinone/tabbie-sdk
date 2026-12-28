package cat.tabbie.sdk.moment;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.platform.Execution;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Relation;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.target.Target;
import lombok.NonNull;

/**
 * Builds a release's files from what it published, once on each machine, such
 * as by running a mod loader's installer over it. Core lays the release's
 * files into Home's scratch space, as their install shapes say, and hands each
 * {@link At} at the build, in order, what the one before returned, the first
 * an {@link Unsaid} naming what is built; then it runs what the last one
 * returns says, as its {@link Running}, in that folder. It keeps the folder as
 * the run leaves it, less the files it laid in, as the release's files for
 * that target, and each Cat on them has them installed. A build nothing is at
 * keeps the release's files as they are.
 *
 * <p>
 * It runs on Home, before any Cat has the files, so nothing is before or after
 * it, as {@link NothingBeforeOrAfter} says.
 */
@Ruled(Build.NothingBeforeOrAfter.class)
public sealed interface Build extends Call permits Build.Unsaid, Build.Running {

  /**
   * A build saying nothing to run yet, as core hands the first {@code At} the
   * build.
   *
   * @param target what the release is built for: its distribution, version
   *               and environment
   */
  record Unsaid(@NonNull Target target) implements Build {
  }

  /**
   * What a build says core runs, in the folder the release's files are laid
   * into, until it ends.
   *
   * @param execution what core runs
   */
  record Running(@NonNull Execution execution) implements Build {
  }

  /**
   * Nothing is before or after a build: it runs on Home, before any Cat has
   * the files, so a {@link Moment moment} would have nothing in a Cat to act
   * on. An {@link At} says what it runs.
   *
   * @param moments the call each moment takes
   */
  record NothingBeforeOrAfter(@Require(Moment.Takes.class) @NonNull Relation<Moment.Taking> moments)
      implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return Outcome.Verdict.of(moments.about(element)
          .map(taking -> Reason.Declaration.of(NothingBeforeOrAfter.class, taking.about().display(),
              "%s acts before and after a build, but a build runs on Home before any Cat has its files, so "
                  + "nothing is before or after it.")
              .withFix(new Fix.Help("Make it an At<Build>, saying what the build runs."))));
    }
  }
}
