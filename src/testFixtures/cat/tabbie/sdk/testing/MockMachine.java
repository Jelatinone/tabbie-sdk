package cat.tabbie.sdk.testing;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import cat.tabbie.sdk.failure.Refusal;
import cat.tabbie.sdk.platform.Machine;
import cat.tabbie.sdk.platform.Port;
import cat.tabbie.sdk.platform.Resource;
import cat.tabbie.sdk.target.Platform;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * A machine for tests, standing for where a Cat runs: on one platform,
 * writing down each resource claimed, in order, and refusing one something
 * else holds, as a host refuses a port another program listens on. A resource
 * is held whole: a port is held for its protocol, so the same number may be
 * claimed for the other.
 *
 * @apiNote Claims change it, so a test makes its own. It is safe for
 *          concurrent use, as core's machines are.
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public final class MockMachine implements Machine {

  Platform platform;

  Set<Resource> held = new LinkedHashSet<>();

  List<Resource> claimed = new ArrayList<>();

  /**
   * Makes a machine on a platform, holding nothing and with nothing claimed.
   *
   * @param platform the platform it runs a Cat on
   */
  private MockMachine(@NonNull Platform platform) {
    this.platform = platform;
  }

  /**
   * Gives a machine running a Cat on a platform, where nothing else holds
   * anything.
   *
   * @param platform the platform
   * @return the machine, with nothing claimed yet
   */
  public static MockMachine on(@NonNull Platform platform) {
    return new MockMachine(platform);
  }

  /**
   * Says something else on the machine holds resources, so a claim of any of
   * them is refused.
   *
   * @param resources the resources
   * @return this machine
   */
  public synchronized MockMachine holding(@NonNull Resource... resources) {
    held.addAll(List.of(resources));
    return this;
  }

  /**
   * Returns every resource claimed so far, in order.
   *
   * @return the resources, empty when none was
   */
  public synchronized List<Resource> claimed() {
    return List.copyOf(claimed);
  }

  /**
   * Claims a resource, unless something else holds it.
   *
   * @param resource the resource
   * @throws Refusal with {@link cat.tabbie.sdk.failure.Reason.Declined} when
   *                 something else holds it
   */
  @Override
  public synchronized void claim(@NonNull Resource resource) throws Refusal {
    if (held.contains(resource)) {
      throw switch (resource) {
        case Port port -> Refusal.of("Port %d/%s is held by something else.", port.number(), port.protocol());
      };
    }
    claimed.add(resource);
  }

  @Override
  public Platform platform() {
    return platform;
  }

  /**
   * Runs work with this machine bound, as the runner binds one for each Cat's
   * work.
   *
   * @param <Result> what the work returns
   * @param work     the work
   * @return what it returns
   * @throws IOException when it fails or is refused
   */
  public <Result> Result run(@NonNull Machine.Work<Result> work) throws IOException {
    return Machine.call(this, work);
  }
}
