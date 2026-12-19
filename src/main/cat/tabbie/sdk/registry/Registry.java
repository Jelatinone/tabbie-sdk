package cat.tabbie.sdk.registry;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Identity;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.rule.Fact;
import cat.tabbie.sdk.rule.Ordinance;
import cat.tabbie.sdk.rule.Rule;
import lombok.NonNull;

/**
 * What every loaded module adds to tabbie: their {@link Registration
 * registrations}, linked by reading their types together, so what one module
 * names in another is found there. A registry is read once, when core loads
 * its modules, and never changes.
 *
 * <p>
 * Each listed type, and every type nested in it, goes into one
 * {@link Ordinance}, whose facts are all there is to know of them: which type
 * an identifier names, the line each distribution reads, where files are
 * installed. The same rules were interpreted while each module compiled, over
 * that module alone. They are interpreted again because the SDK a module runs
 * against may not be the one it compiled against, and because here they see
 * every module, so an identifier two modules share is refused by the rule that
 * refuses it within one.
 *
 * <p>
 * A module is read whole or not at all. One whose index can't be read, that
 * lists a type another lists, or with anything a rule refuses, is
 * {@link #refused() refused} with every reason, and the others load without
 * it. Leaving one out can leave another naming a distribution no loaded module
 * registers, which refuses that one too, until none is.
 *
 * @param registrations registrations, in the order they were found, those
 *                      refused left out
 * @param ordinance     the ordinance over their types, with every fact and
 *                      refusal
 * @param refused       each module refused, by its origin, with every reason
 *                      it was refused for
 */
public record Registry(
    @NonNull List<Registration> registrations,
    @NonNull Ordinance ordinance,
    @NonNull Map<String, List<Reason>> refused) {

  /**
   * Copies the registrations and the refusals.
   */
  public Registry {
    registrations = List.copyOf(registrations);
    refused = Map.copyOf(refused);
  }

  /**
   * Reads registrations into a registry. A module that can't be read is
   * refused, and the rest are read without it.
   *
   * @param registrations registrations, in the order they were found
   * @return the registry, with the modules it refused and why
   */
  public static Registry of(@NonNull List<Registration> registrations) {
    return of(registrations, Map.of());
  }

  /**
   * Reads registrations into a registry, refusing more modules until every
   * one left reads.
   *
   * @param registrations the registrations left to read
   * @param refused       the modules refused so far, by origin
   * @return the registry
   */
  private static Registry of(List<Registration> registrations, Map<String, List<Reason>> refused) {
    Map<Type, List<Registration>> holders = new LinkedHashMap<>();
    registrations.forEach(registration -> registration.types().stream()
        .flatMap(type -> nested(Type.of(type)))
        .distinct()
        .forEach(type -> holders.computeIfAbsent(type, _ -> new ArrayList<>()).add(registration)));
    Ordinance ordinance = Ordinance.runtime(holders.keySet());
    Map<String, List<Reason>> found = new LinkedHashMap<>();
    holders.forEach((type, holding) -> {
      if (holding.size() > 1) {
        holding.forEach(each -> refuse(found, each, new Reason.Registry.Duplicate(type.binary())));
      }
    });
    ordinance.refused().forEach(each -> holders.get(each.about().around().getFirst())
        .forEach(registration -> refuse(found, registration, each.reason())));
    if (found.isEmpty()) {
      return new Registry(registrations, ordinance, refused);
    }
    Map<String, List<Reason>> more = new LinkedHashMap<>(refused);
    more.putAll(found);
    return of(registrations.stream().filter(each -> !more.containsKey(each.origin())).toList(), more);
  }

  /**
   * Streams a type and every type nested in it.
   *
   * @param type the type
   * @return the types, the type first
   */
  private static Stream<Type> nested(Type type) {
    return Stream.concat(Stream.of(type), type.nested().stream().flatMap(Registry::nested));
  }

  /**
   * Refuses a module for a reason, once, beside any it was refused for
   * already.
   *
   * @param refused      the modules refused so far, by origin, which this adds
   *                     to
   * @param registration the module's registration
   * @param reason       why
   */
  private static void refuse(Map<String, List<Reason>> refused, Registration registration, Reason reason) {
    List<Reason> reasons = refused.computeIfAbsent(registration.origin(), _ -> new ArrayList<>());
    if (!reasons.contains(reason)) {
      reasons.add(reason);
    }
  }

  /**
   * Loads every registration the SDK's class loader finds: those of the
   * modules and the class path beside the SDK, which registers nothing
   * itself.
   *
   * @return the registry, with the modules it refused and why
   * @throws IOException when the loader can't list the indexes
   */
  public static Registry load() throws IOException {
    return load(Registry.class.getClassLoader());
  }

  /**
   * Loads every registration a class loader finds: those of the modules it
   * defines, and those on its class path, each index on its own, so one that
   * can't be read refuses only its module.
   *
   * @param loader class loader to read through
   * @return the registry, with the modules it refused and why
   * @throws IOException when the loader can't list the indexes
   */
  public static Registry load(@NonNull ClassLoader loader) throws IOException {
    List<Registration> registrations = new ArrayList<>();
    Map<String, List<Reason>> refused = new LinkedHashMap<>();
    for (URL found : Collections.list(loader.getResources(Registration.INDEX))) {
      try {
        registrations.add(Registration.of(found, loader));
      } catch (IOException exception) {
        refused.put(found.toString(), List.of(new Reason.Registry.Unreachable(found.toString())));
      } catch (Violation violation) {
        refused.put(found.toString(), List.of(violation.reason()));
      }
    }
    return of(registrations, refused);
  }

  /**
   * Loads every registration in a module layer and the layers it builds on,
   * as core does for the extensions it loads into layers of their own: the
   * layer's modules first, then each layer beneath, each module by name
   * within its layer. A module whose index can't be read is refused alone.
   *
   * @param layer layer to load from
   * @return the registry, with the modules it refused and why
   */
  public static Registry load(@NonNull ModuleLayer layer) {
    Set<ModuleLayer> layers = new LinkedHashSet<>();
    Deque<ModuleLayer> pending = new ArrayDeque<>(List.of(layer));
    while (!pending.isEmpty()) {
      ModuleLayer next = pending.removeFirst();
      if (layers.add(next)) {
        pending.addAll(next.parents());
      }
    }
    List<Registration> registrations = new ArrayList<>();
    Map<String, List<Reason>> refused = new LinkedHashMap<>();
    for (ModuleLayer loaded : layers) {
      for (Module module : loaded.modules().stream().sorted(Comparator.comparing(Module::getName)).toList()) {
        try {
          Registration.of(module).ifPresent(registrations::add);
        } catch (IOException exception) {
          refused.put(module.getName(), List.of(new Reason.Registry.Unreachable(module.getName())));
        } catch (Violation violation) {
          refused.put(module.getName(), List.of(violation.reason()));
        }
      }
    }
    return of(registrations, refused);
  }

  /**
   * Finds the type an identifier names, read as a kind. An identifier is what
   * users and files write; everything past here goes by the type.
   *
   * @param <Kind>   the kind
   * @param identity the identifier
   * @param kind     the kind it is read as, such as
   *                 {@code Distribution.class}
   * @return the type, or empty when none is registered by it, or it isn't of
   *         that kind
   */
  public <Kind> Optional<Type> named(@NonNull Identity<Kind> identity, @NonNull Class<Kind> kind) {
    return ordinance.facts(Registered.NamesIdentifier.class).stream()
        .filter(named -> named.identity().equals(identity) && named.about().is(kind))
        .map(Registered.Named::about)
        .findFirst();
  }

  /**
   * Finds one fact about the type an identifier names, such as the line a
   * distribution reads. Something wanting several about each type joins them
   * from the {@link #ordinance()}.
   *
   * @param <Held>   the kind of fact
   * @param identity the identifier
   * @param source   the rule giving it, such as
   *                 {@code Catalog.OneNearest.class}
   * @return the fact, or empty when there is none, or no type is registered by
   *         the identifier
   */
  public <Held extends Fact> Optional<Held> about(@NonNull Identity<?> identity,
      @NonNull Class<? extends Rule<Held>> source) {
    return ordinance.facts(Registered.NamesIdentifier.class).stream()
        .filter(named -> named.identity().equals(identity))
        .findFirst()
        .flatMap(named -> ordinance.facts(source).about(named.about()));
  }
}
