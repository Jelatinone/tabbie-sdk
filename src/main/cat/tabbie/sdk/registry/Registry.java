package cat.tabbie.sdk.registry;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.rule.Ruling;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;

/**
 * Everything tabbie knows of, read from every {@link Registration}: every
 * type each loaded module lists, and every type nested in each, as read, and
 * every name the modules claim for them. A registry is read once, when core
 * loads its modules, and never changes.
 *
 * <p>
 * Each listed type, and every type nested in it, is read as a {@link Type}
 * and checked by its compile rules, as the processor checks it while the
 * module compiles. The processor writes the index a module is found by, so
 * every module met them once; they run again because the SDK a module runs
 * against may not be the one it compiled against. Then the runtime rules
 * declaring a {@link Claim} run, handed each type as loaded: a registered
 * type's identifier, a {@code @Catalog}'s line, a record's key. What each
 * claim means, and how it is looked up, is its own; the registry holds them.
 * Last, the runtime rules needing the registry itself run.
 *
 * <p>
 * A module is read whole or not at all. One whose index can't be read, whose
 * types break a rule, or that claims a type, or a name another module claims
 * among claims of one kind, is {@link #refused() refused} with every reason,
 * every claimant of a name alike, and the others load without it. Leaving one
 * out can leave another naming a distribution no loaded module registers,
 * which refuses that one too, until none is.
 *
 * @param registrations registrations, in the order they were found, those
 *                      refused left out
 * @param declarations  every listed type and every type nested in it, as
 *                      read, by type
 * @param claims        every name the modules claim, in the order they were
 *                      read
 * @param refused       each module refused, by its origin, with every reason
 *                      it was refused for
 */
public record Registry(
    @NonNull List<Registration> registrations,
    @NonNull Map<Class<?>, Type> declarations,
    @NonNull List<Claim> claims,
    @NonNull Map<String, List<Reason>> refused) {

  /**
   * Copies the registrations, the declarations, the claims and the refusals.
   */
  public Registry {
    registrations = List.copyOf(registrations);
    declarations = Map.copyOf(declarations);
    claims = List.copyOf(claims);
    refused = Map.copyOf(refused);
  }

  /**
   * Reads registrations into a registry: each listed type's identifier,
   * from its {@link Registered} annotation, every registered type's line,
   * and every registered type's declarations. A module
   * that can't be read is refused, and the rest are read without it.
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
    Reading reading = new Reading();
    registrations.forEach(reading::read);
    Map<String, List<Reason>> settled = reading.settle();
    Map<String, List<Reason>> found = settled;
    if (settled.isEmpty()) {
      Registry registry = reading.registry(registrations, refused);
      found = reading.judge(registry);
      if (found.isEmpty()) {
        return registry;
      }
    }
    Map<String, List<Reason>> more = new LinkedHashMap<>(refused);
    more.putAll(found);
    return of(registrations.stream().filter(each -> !more.containsKey(each.origin())).toList(), more);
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
   * Returns the claims of one kind, as the owner of that kind looks them up.
   *
   * @param <Claimed> the kind
   * @param kind      the kind, such as {@code Registered.Id.class}
   * @return the claims of that kind, in the order they were read, empty when
   *         none is
   */
  public <Claimed extends Claim> List<Claimed> claimed(@NonNull Class<Claimed> kind) {
    return claims.stream().filter(kind::isInstance).map(kind::cast).toList();
  }

  /**
   * One reading of registrations: every type each module lists and
   * declares, and every name each claims, gathered as the types are read,
   * then settled together, with every refusal kept by the module it refuses
   * rather than thrown.
   */
  @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
  private static final class Reading {

    Map<Class<?>, Type> declarations = new LinkedHashMap<>();

    Map<Class<?>, Ruling> rulings = new HashMap<>();

    Map<Class<?>, String> origins = new HashMap<>();

    List<Claim> claims = new ArrayList<>();

    Map<Claim, String> claimants = new HashMap<>();

    Map<String, List<String>> claimedTypes = new LinkedHashMap<>();

    Map<String, List<Reason>> refused = new LinkedHashMap<>();

    /**
     * Reads one module's listed types: each one's declaration and those of
     * the types nested in it, checked, then the names each claims.
     *
     * @param registration the module's registration
     */
    void read(Registration registration) {
      for (Class<?> type : registration.types()) {
        claimedTypes.computeIfAbsent(type.getName(), _ -> new ArrayList<>()).add(registration.origin());
        declare(type, registration.origin());
      }
    }

    /**
     * Settles what was read together: every name claimed twice among claims
     * of one kind, or a type two modules list, refuses each module claiming
     * it.
     *
     * @return the modules refused, by origin, empty when none is
     */
    Map<String, List<Reason>> settle() {
      Map<List<String>, List<String>> named = new LinkedHashMap<>();
      claims.forEach(claim -> named.computeIfAbsent(List.of(claim.getClass().getName(), claim.name()),
          _ -> new ArrayList<>()).add(claimants.get(claim)));
      named.forEach((name, claiming) -> refuseEach(name.getLast(), claiming));
      claimedTypes.forEach(this::refuseEach);
      return refused;
    }

    /**
     * Makes the registry of what was read, once it is settled with nothing
     * refused.
     *
     * @param registrations the registrations read
     * @param refused       the modules refused before
     * @return the registry
     */
    Registry registry(List<Registration> registrations, Map<String, List<Reason>> refused) {
      return new Registry(registrations, declarations, claims, refused);
    }

    /**
     * Judges every declaration by the runtime rules that need the loaded class
     * and the registry itself in hand.
     *
     * @param registry the registry of what was read
     * @return the modules refused, by origin, empty when none is
     */
    Map<String, List<Reason>> judge(Registry registry) {
      declarations.keySet().forEach(type -> {
        try {
          rulings.get(type).run(Map.of(Class.class, type, Registry.class, registry))
              .forEach(reason -> refuse(origins.get(type), reason));
        } catch (Violation violation) {
          refuse(origins.get(type), violation.reason());
        } catch (IOException exception) {
          refuse(origins.get(type), new Reason.Registry.Unreachable(type.getName()));
        }
      });
      return refused;
    }

    /**
     * Reads a type, and every type nested in it, as declarations: checks each
     * by its compile rules, refusing its module for each refusal, then
     * gathers the names it claims, each once.
     *
     * @param type   the type
     * @param origin the module it is read from
     */
    private void declare(Class<?> type, String origin) {
      if (declarations.containsKey(type)) {
        return;
      }
      Type declaration = Type.of(type);
      Ruling ruling = Ruling.of(declaration);
      declarations.put(type, declaration);
      rulings.put(type, ruling);
      origins.put(type, origin);
      ruling.check().forEach(reason -> refuse(origin, reason));
      try {
        ruling.declared(Map.of(Class.class, type), Claim.class).stream().distinct().forEach(claim -> {
          claims.add(claim);
          claimants.put(claim, origin);
        });
      } catch (Violation violation) {
        refuse(origin, violation.reason());
      } catch (IOException exception) {
        refuse(origin, new Reason.Registry.Unreachable(type.getName()));
      }
      for (Class<?> nested : type.getDeclaredClasses()) {
        declare(nested, origin);
      }
    }

    /**
     * Refuses every module claiming a name, when more than one claims it.
     *
     * @param name     the name
     * @param claiming the modules claiming it, once for each claim
     */
    private void refuseEach(String name, List<String> claiming) {
      if (claiming.size() > 1) {
        claiming.stream().distinct().forEach(origin -> refuse(origin, new Reason.Registry.Duplicate(name)));
      }
    }

    /**
     * Refuses a module for a reason, beside any it was refused for already.
     *
     * @param origin the module
     * @param reason why
     */
    private void refuse(String origin, Reason reason) {
      refused.computeIfAbsent(origin, _ -> new ArrayList<>()).add(reason);
    }
  }
}
