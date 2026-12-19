package cat.tabbie.sdk.target;

import java.util.Arrays;
import java.util.Locale;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.registry.Registry;
import lombok.NonNull;

/**
 * What a Coat runs: a distribution, one of its versions, and the environment
 * it runs in, such as {@code acme:modded/2.4.1/server}. A target
 * names its distribution by identifier, so it is plain data; whether the
 * distribution is registered, reads the version and runs in the environment is
 * checked against the {@link Registry} when text becomes a target.
 * The platform it runs on is not part of it, so a Cat moved to another machine
 * or into a container keeps its target.
 *
 * @param distribution the distribution's identifier
 * @param version      one of the distribution's versions
 * @param environment  the environment it runs in
 */
public record Target(
    @NonNull Identity<Distribution> distribution,
    @NonNull Version<?> version,
    @NonNull Environment environment) {

  /**
   * Checks every part is given.
   */
  public Target {
  }

  /**
   * Returns stable text naming the target, for persistence: the
   * distribution's identifier, the version's and the environment's, joined by
   * slashes. Targets that {@link #match(Target)} share canonical text.
   *
   * @return canonical target text, such as
   *         {@code acme:modded/2.4.1/server}
   */
  public String canonical() {
    return String.format("%s/%s/%s", distribution, version.id(), environment.name().toLowerCase(Locale.ROOT));
  }

  /**
   * Parses canonical target text, reading its version in its distribution's
   * line.
   *
   * @param canonical canonical target text
   * @param registry  the registry finding the distribution and its versions
   * @return the target
   * @throws IllegalArgumentException when the text is not canonical, names a
   *                                  distribution no module registers, a
   *                                  version its line can't read, or an
   *                                  environment it doesn't run in
   */
  public static Target parse(@NonNull String canonical, @NonNull Registry registry) {
    String[] parts = canonical.split("/", -1);
    if (parts.length != 3) {
      throw new IllegalArgumentException(String.format(
          "%s is not target text, such as acme:modded/2.4.1/server.", canonical));
    }
    Identity<Distribution> distribution = Identity.parse(parts[0]);
    if (registry.named(distribution, Distribution.class).isEmpty()) {
      throw new IllegalArgumentException(String.format("No module registers the distribution %s.", distribution));
    }
    Version<?> version = registry.about(distribution, Catalog.OneNearest.class)
        .<Version<?>>map(reads -> reads.version(parts[1]))
        .orElseThrow(() -> new IllegalArgumentException(String.format(
            "%s reads no line of versions, so it has no version %s.", distribution, parts[1])));
    Environment environment = Arrays.stream(Environment.values())
        .filter(candidate -> candidate.name().toLowerCase(Locale.ROOT).equals(parts[2]))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException(String.format(
            "%s is not an environment, such as server or client.", parts[2])));
    if (!registry.about(distribution, Applies.OneNearestEnvironments.class)
        .map(runs -> runs.environments().contains(environment))
        .orElse(false)) {
      throw new IllegalArgumentException(String.format("%s doesn't run as a %s.", distribution, parts[2]));
    }
    Target target = new Target(distribution, version, environment);
    if (!target.canonical().equals(canonical)) {
      throw new IllegalArgumentException(String.format("%s is not canonical; it is written %s.", canonical,
          target.canonical()));
    }
    return target;
  }

  /**
   * Whether another target names the same distribution, version and
   * environment.
   *
   * @param other target to compare
   * @return whether they match
   */
  public boolean match(@NonNull Target other) {
    return distribution.equals(other.distribution)
        && version.id().equals(other.version.id())
        && environment == other.environment;
  }
}
