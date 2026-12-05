package cat.tabbie.sdk.platform;

import java.io.IOException;

import cat.tabbie.sdk.failure.Refusal;
import lombok.NonNull;

/**
 * Where a Cat runs, as core gives it to an extension's code: the host for a
 * Persistent Cat, or a container for an Ephemeral one. Code written against it
 * never learns which, and never reaches past it to the machine itself:
 * everything core does on the machine for an extension is a method here, so a
 * new ability is a new method, never a way around it.
 *
 * <p>
 * Core implements it once for each way a Cat runs, and once for rehearsals,
 * which record what's asked rather than doing it. The runner binds the one
 * for the work running now, and {@link #current()} finds it. What code asks
 * of it is worked out with the plan and applied with the rest of it, so a
 * refusal here refuses the start before anything changes.
 */
public interface Machine {

  /**
   * The machine bound for the work running now, which {@link #call} binds and
   * {@link #current()} reads.
   */
  ScopedValue<Machine> CURRENT = ScopedValue.newInstance();

  /**
   * Refuses every claim, since no Cat runs here: the machine
   * {@link #current()} gives when none is bound.
   */
  Machine REFUSING = new Machine() {

    @Override
    public void claim(Resource resource) throws Refusal {
      throw Refusal.of(switch (resource) {
        case Port port -> String.format("Nothing runs a Cat here, so port %d/%s can't be claimed.", port.number(),
            port.protocol());
      });
    }

    @Override
    public void release(Resource resource) {
    }
  };

  /**
   * Claims a resource for the Cat while it runs: a port published from a
   * container, or checked free on the host and claimed by no other Cat.
   *
   * @param resource the resource
   * @throws Refusal with {@link cat.tabbie.sdk.failure.Reason.Declined} when
   *                 the machine can't give it, saying why
   */
  void claim(@NonNull Resource resource) throws Refusal;

  /**
   * Releases a resource claimed before, after the Cat's game ends.
   *
   * @param resource the resource
   */
  void release(@NonNull Resource resource);

  /**
   * Returns the machine bound for the work running now.
   *
   * @return the machine, or one refusing every claim when none is bound
   */
  static Machine current() {
    return CURRENT.orElse(REFUSING);
  }

  /**
   * Runs work with a machine bound, as the runner does for each Cat's work
   * and the checks do for theirs.
   *
   * @param <Result> what the work returns
   * @param machine  the machine
   * @param work     the work
   * @return what the work returns
   * @throws IOException when the work fails or is refused
   */
  static <Result> Result call(@NonNull Machine machine, @NonNull Work<Result> work) throws IOException {
    return ScopedValue.where(CURRENT, machine).call(work::call);
  }

  /**
   * Work run with a machine bound.
   *
   * @param <Result> what it returns
   */
  @FunctionalInterface
  interface Work<Result> {

    /**
     * Does the work.
     *
     * @return what it returns
     * @throws IOException when it fails or is refused
     */
    Result call() throws IOException;
  }
}
