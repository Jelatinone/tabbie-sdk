package cat.tabbie.sdk.registry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.form.Properties;
import cat.tabbie.sdk.metatabbie.Collar;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.shape.Shaped;
import cat.tabbie.sdk.shape.Tracked;
import cat.tabbie.sdk.shape.Untracked;
import cat.tabbie.sdk.target.Applies;
import cat.tabbie.sdk.target.Environment;
import lombok.NonNull;

/**
 * The rules every declaration is checked by, written once: by the processor
 * while a module compiles, and by the registry when it loads one, so both
 * refuse the same declarations with the same
 * {@link Reason.Declaration reasons}. Each reason names the declaration, says
 * what is wrong, then what to write.
 *
 * <p>
 * A shape is marked where it redefines another, kept only where that changes
 * something, laid out with plain names and a {@code %s} only where it means
 * something, one per Collar as its declaration says, and named without the
 * extension its form adds. An {@code @Applies} is written only where
 * something reads it, with bounds that are release numbers. Each rule answers
 * on its own, and a declaration's refusals are every rule's together.
 */
public final class Rules {

  private static final String SHAPED = Shaped.class.getCanonicalName();

  private static final String TRACKED = Tracked.class.getCanonicalName();

  private static final String UNTRACKED = Untracked.class.getCanonicalName();

  private static final String FORM = Form.class.getCanonicalName();

  private static final String COLLAR = Collar.class.getCanonicalName();

  private static final String DISTRIBUTION = Distribution.class.getCanonicalName();

  private static final String PROPERTIES = Properties.class.getCanonicalName();

  private static final String ENUM = Enum.class.getCanonicalName();

  private static final String PARAMETER = Parameter.class.getCanonicalName();

  private static final String LIST = List.class.getCanonicalName();

  private static final String WHERE = "a shape whose file keeps keys, a distribution or a Collar kind";

  private static final List<String> WRAPPERS = List.of(Optional.class.getCanonicalName(),
      List.class.getCanonicalName());

  private static final Set<String> SIDES = Stream.of(Environment.values())
      .map(Environment::name)
      .collect(Collectors.toUnmodifiableSet());

  private static final Set<String> WORDED = Parameter.TYPES.stream()
      .map(Class::getCanonicalName)
      .collect(Collectors.toUnmodifiableSet());

  private static final Set<String> NUMBERS = Stream.of(byte.class, Byte.class, short.class, Short.class, int.class,
      Integer.class, long.class, Long.class, float.class, Float.class, double.class, Double.class)
      .map(Class::getCanonicalName)
      .collect(Collectors.toUnmodifiableSet());

  private Rules() {
  }

  /**
   * Checks one declaration's own rules: its marker, its tracking, its path,
   * what it reads, the records it keeps, what it wears and where it applies.
   * A declaration that is no shape and says nothing a shape says passes.
   *
   * @param declaration the declaration
   * @return every refusal, empty when it passes
   */
  public static List<Reason.Declaration> check(@NonNull Declaration declaration) {
    return Stream.of(marker(declaration).stream(), tracking(declaration).stream(), names(declaration),
        elements(declaration).stream(), parameters(declaration), records(declaration), outfits(declaration),
        applies(declaration))
        .flatMap(refusals -> refusals)
        .toList();
  }

  /**
   * Every redefinition says so with {@code @Shaped}, bare where it stays; a
   * bare {@code @Shaped} only on a redefinition; and one changing nothing says
   * nothing.
   */
  private static Optional<Reason.Declaration> marker(Declaration declaration) {
    String name = declaration.type().display();
    Optional<String> redefined = declaration.redefines().stream().findFirst().map(each -> each.type().display());
    boolean bare = declaration.marked() && declaration.written().isEmpty();
    if (redefined.isPresent() && !declaration.marked()) {
      return Optional.of(new Reason.Declaration.Unmarked(name, redefined.get()));
    }
    if (redefined.isEmpty() && bare && declaration.kind().isPresent()) {
      return Optional.of(new Reason.Declaration.Stray(name));
    }
    if (redefined.isPresent() && bare && declaration.type().annotations().equals(List.of(SHAPED))
        && declaration.type().empty()) {
      return Optional.of(new Reason.Declaration.Same(name, redefined.get()));
    }
    return Optional.empty();
  }

  /**
   * {@code @Tracked} and {@code @Untracked} only where they change something,
   * and never both.
   */
  private static Optional<Reason.Declaration> tracking(Declaration declaration) {
    Declaration.Type type = declaration.type();
    boolean tracked = type.has(TRACKED);
    boolean untracked = type.has(UNTRACKED);
    if (tracked && untracked) {
      return Optional.of(new Reason.Declaration.Torn(type.display()));
    }
    if (!tracked && !untracked || declaration.metatabbie()) {
      return Optional.empty();
    }
    Declaration.Kept around = declaration.around();
    return Optional.of(around)
        .filter(kept -> kept.kept() == tracked)
        .map(kept -> new Reason.Declaration.Idle(type.display(), tracked ? "Tracked" : "Untracked", kept.why()));
  }

  /**
   * A path of plain names, each {@code %s} where it means something, and the
   * form's extensions; and a collared shape names its own path.
   */
  private static Stream<Reason.Declaration> names(Declaration declaration) {
    if (declaration.written().isEmpty()) {
      return declaration.collared() && !declaration.metatabbie()
          ? Stream.of(new Reason.Declaration.Nameless(declaration.type().display(), "%s"))
          : Stream.empty();
    }
    return parts(declaration)
        .or(() -> unsaid(declaration))
        .map(Stream::of)
        .orElseGet(() -> Stream.concat(wildcards(declaration).stream(), extensions(declaration)));
  }

  /**
   * Each part one plain name, inside where the shape is declared, with no
   * {@code %} format but {@code %s}.
   */
  private static Optional<Reason.Declaration> parts(Declaration declaration) {
    String name = declaration.type().display();
    List<String> written = declaration.written();
    String joined = String.join("/", written);
    Optional<String> odd = written.stream()
        .filter(part -> part.isEmpty() || part.equals(".") || part.equals("..") || part.equals("...")
            || part.contains("/") || part.contains("\\"))
        .findFirst();
    if (odd.filter("..."::equals).isPresent()) {
      return Optional.of(new Reason.Declaration.Deep(name, joined));
    }
    if (odd.isPresent()) {
      return Optional.of(new Reason.Declaration.Escape(name, joined, odd.get()));
    }
    if (joined.replace("%s", "").contains("%")) {
      return Optional.of(new Reason.Declaration.Wild.Format(name, joined));
    }
    return Optional.empty();
  }

  /**
   * A Collar's part given a path of its own says {@code @Collared}, so its
   * {@code %s} reads as the Collar's name.
   */
  private static Optional<Reason.Declaration> unsaid(Declaration declaration) {
    return declaration.redefines().stream()
        .findFirst()
        .filter(moved -> !declaration.collared() && declaration.oneEach())
        .map(moved -> new Reason.Declaration.Unsaid(declaration.type().display(), moved.type().display()));
  }

  /**
   * Each {@code %s} where it means something: one in the last part, two on a
   * collared list, the Collar's name on a collared node, and none in what is
   * one per Collar already.
   */
  private static Optional<Reason.Declaration> wildcards(Declaration declaration) {
    String name = declaration.type().display();
    List<String> written = declaration.written();
    String joined = String.join("/", written);
    List<Declaration.Segment> segments = declaration.path().segments();
    long wildcards = segments.stream().mapToLong(Declaration.Segment::wildcards).sum();
    Declaration.Segment last = segments.getLast();
    boolean many = declaration.many();
    if (declaration.collared()) {
      long collars = segments.stream()
          .filter(each -> each.stands().filter(Declaration.Stands.COLLAR::equals).isPresent())
          .count();
      Optional<Reason.Declaration> enclosed = declaration.perCollarAround().map(around -> enclosed(name, around));
      if (enclosed.isPresent()) {
        return enclosed;
      }
      if (many && (collars != 1 || last.wildcards() != 1 || wildcards != 2)) {
        List<String> example = written.size() > 1 ? written : List.of(last.text(), "%s");
        return Optional.of(new Reason.Declaration.Herd(name, declaration.kind().orElseThrow().noun(),
            String.join(", ", example.stream().map(each -> String.format("\"%s\"", each)).toList())));
      }
      if (!many && wildcards != 1) {
        return Optional.of(new Reason.Declaration.Nameless(name, String.format("%%s_%s", last.text())));
      }
      return Optional.empty();
    }
    if (wildcards > 1) {
      return Optional.of(new Reason.Declaration.Wild.Many(name, joined));
    }
    if (wildcards == 1 && last.wildcards() == 0) {
      return Optional.of(new Reason.Declaration.Wild.Early(name, joined));
    }
    if (many && wildcards == 0) {
      return Optional.of(new Reason.Declaration.Tame(name, declaration.kind().orElseThrow().shown(), joined));
    }
    return Optional.empty();
  }

  /**
   * A file named without the extension its form adds, and a strict extension
   * the form reads.
   */
  private static Stream<Reason.Declaration> extensions(Declaration declaration) {
    List<String> extensions = declaration.extensions();
    Optional<Declaration.Type> form = declaration.form();
    if (form.isEmpty() || extensions.isEmpty()) {
      return Stream.empty();
    }
    String name = declaration.type().display();
    String reads = form.get().name();
    String last = declaration.written().getLast();
    Optional<Reason.Declaration> doubled = extensions.stream()
        .filter(extension -> last.endsWith(String.format(".%s", extension)))
        .findFirst()
        .map(extension -> {
          String stem = last.substring(0, last.length() - extension.length() - 1);
          String fix = extension.equals(extensions.getFirst())
              ? String.format("@Shaped(\"%s\")", stem)
              : String.format("@Shaped(value = \"%s\", extension = \"%s\")", stem, extension);
          return new Reason.Declaration.Doubled(name, last, reads, fix);
        });
    Optional<Reason.Declaration> foreign = declaration.strict()
        .filter(strict -> !extensions.contains(strict))
        .map(strict -> new Reason.Declaration.Foreign(name, strict, reads, extensions));
    return Stream.concat(doubled.stream(), foreign.stream());
  }

  /**
   * What a shape reads is a form or a Collar; {@code Of<@Collared F>} only on
   * a list, outside what is one per Collar already; and a folder read as a
   * Collar says how it is one per Collar.
   */
  private static Optional<Reason.Declaration> elements(Declaration declaration) {
    String name = declaration.type().display();
    Optional<Declaration.Type> read = declaration.type().of().flatMap(Declaration.Use::type);
    if (read.isPresent() && !read.get().is(FORM) && !read.get().is(COLLAR)) {
      return Optional.of(new Reason.Declaration.Unread(name, read.get().display()));
    }
    if (declaration.eachCollared()) {
      return declaration.many()
          ? declaration.perCollarAround().map(around -> enclosed(name, around))
          : declaration.kind().map(kind -> new Reason.Declaration.Single(name, kind.noun()));
    }
    return declaration.form()
        .filter(form -> form.is(COLLAR) && declaration.type().of().isPresent() && !declaration.collared()
            && declaration.perCollarAround().isEmpty())
        .map(form -> new Reason.Declaration.Uncollared(name, form.name(), declaration.many()));
  }

  /**
   * A parameter is a default method taking nothing, of a shape whose file
   * keeps keys, a distribution or a Collar kind, kept with its Cat under a
   * registered owner, of a type a parameter can be, bounded only as a
   * number, the right way round; an override takes its key and bounds from
   * the original; and no two share a key.
   */
  private static Stream<Reason.Declaration> parameters(Declaration declaration) {
    Declaration.Type type = declaration.type();
    List<Declaration.Method> declared = type.record()
        ? List.of()
        : type.methods().stream().filter(method -> method.has(PARAMETER)).toList();
    if (declared.isEmpty()) {
      return Stream.empty();
    }
    String name = type.display();
    boolean file = declaration.kind().filter(Declaration.Kind.FILE::equals).isPresent();
    if (!file && !type.is(DISTRIBUTION) && !type.is(COLLAR)) {
      return Stream.of(new Reason.Declaration.Displaced(name, "Parameter", WHERE));
    }
    Optional<Declaration.Type> form = declaration.form();
    if (file && form.filter(each -> each.is(PROPERTIES)).isEmpty()) {
      return Stream.of(new Reason.Declaration.Keyless(name, form.map(Declaration.Type::name)));
    }
    List<Reason.Declaration> refusals = new ArrayList<>();
    if (type.has(UNTRACKED)) {
      refusals.add(new Reason.Declaration.Aside(name));
    }
    if (declaration.key().isEmpty()) {
      refusals.add(new Reason.Declaration.Ownerless(name));
    }
    Map<String, Declaration.Parameter> inherited = new LinkedHashMap<>();
    declaration.inherited().forEach(parameter -> inherited.put(parameter.name(), parameter));
    Map<String, List<String>> keys = new LinkedHashMap<>();
    inherited.values().forEach(parameter -> keys.computeIfAbsent(parameter.key(), _ -> new ArrayList<>())
        .add(parameter.name()));
    for (Declaration.Method method : declared) {
      Declaration.Parameter parameter = Declaration.Parameter.of(method.name(), method.returns(),
          method.annotation(PARAMETER).orElseThrow());
      String at = String.format("%s.%s", name, parameter.name());
      if (inherited.containsKey(parameter.name())) {
        refusals.add(new Reason.Declaration.Restated(at, inherited.get(parameter.name()).key()));
        continue;
      }
      if (method.abstracted()) {
        refusals.add(new Reason.Declaration.Defaultless(at));
      } else if (!method.defaulted() || !method.arguments().isEmpty()) {
        refusals.add(new Reason.Declaration.Unfit(at, "Parameter",
            "is a default method of an interface that takes nothing, whose body gives the default"));
      }
      refusals.addAll(field(at, parameter, file, false));
      keys.computeIfAbsent(parameter.key(), _ -> new ArrayList<>()).add(parameter.name());
      Optional<Declaration.Type> bundle = parameter.type().type().filter(Declaration.Type::record);
      if (bundle.isEmpty()) {
        continue;
      }
      Map<String, List<String>> fields = file ? keys : new LinkedHashMap<>();
      for (Declaration.Component component : bundle.get().components()) {
        String within = String.format("%s.%s", bundle.get().display(), component.name());
        if (component.parameter().isEmpty()) {
          refusals.add(new Reason.Declaration.Unkeyed(within, component.name()
              .replaceAll("([a-z0-9])([A-Z])", "$1-$2")
              .toLowerCase(Locale.ROOT)));
          continue;
        }
        Declaration.Parameter part = Declaration.Parameter.of(component.name(), component.type(),
            component.parameter().get());
        refusals.addAll(field(within, part, file, true));
        fields.computeIfAbsent(part.key(), _ -> new ArrayList<>()).add(part.name());
      }
      if (!file) {
        repeated(bundle.get().display(), fields).ifPresent(refusals::add);
      }
    }
    repeated(name, keys).ifPresent(refusals::add);
    return refusals.stream();
  }

  /**
   * A parameter, or a bundle's field, names a key, has a type a parameter can
   * be, and is bounded only as a number, the right way round.
   */
  private static List<Reason.Declaration> field(String at, Declaration.Parameter parameter, boolean file,
      boolean within) {
    List<Reason.Declaration> refusals = new ArrayList<>();
    if (parameter.key().isEmpty()) {
      refusals.add(new Reason.Declaration.Unkeyed(at, parameter.name()
          .replaceAll("([a-z0-9])([A-Z])", "$1-$2")
          .toLowerCase(Locale.ROOT)));
    }
    Declaration.Use type = parameter.type();
    String shown = type.type().map(Declaration.Type::name).orElse(type.qualified());
    if (!worded(type, file, within)) {
      refusals.add(new Reason.Declaration.Unworded(at, shown, file));
    }
    if (parameter.bounded() && !NUMBERS.contains(type.qualified())) {
      refusals.add(new Reason.Declaration.Unmeasured(at, shown));
    } else if (parameter.min() > parameter.max()) {
      refusals.add(new Reason.Declaration.Reversed(at, parameter.bounds()));
    }
    return refusals;
  }

  /**
   * Whether a type is one a parameter can be: a string, a number, a boolean
   * or an enum; a bundle, but within none; or, outside a file, a list of
   * those.
   */
  private static boolean worded(Declaration.Use type, boolean file, boolean within) {
    if (WORDED.contains(type.qualified()) || type.type().filter(each -> each.is(ENUM)).isPresent()) {
      return true;
    }
    if (type.qualified().equals(LIST)) {
      return !file && type.arguments().size() == 1 && worded(type.arguments().getFirst(), false, within);
    }
    return !within && type.type().filter(Declaration.Type::record).isPresent();
  }

  /**
   * Refuses the first key two parameters share.
   */
  private static Optional<Reason.Declaration> repeated(String name, Map<String, List<String>> keys) {
    return keys.entrySet().stream()
        .filter(entry -> !entry.getKey().isEmpty() && entry.getValue().size() > 1)
        .findFirst()
        .map(entry -> new Reason.Declaration.Repeated(name, entry.getKey(), entry.getValue().get(0),
            entry.getValue().get(1)));
  }

  /**
   * A record Tabbie keeps has a key.
   */
  private static Stream<Reason.Declaration> records(Declaration declaration) {
    return declaration.metatabbie() && declaration.key().isEmpty()
        ? Stream.of(new Reason.Declaration.Ownerless(declaration.type().display()))
        : Stream.empty();
  }

  /**
   * An outfit is a record in the distribution wearing it, of Collar kinds,
   * or an {@code Optional} or {@code List} of one; and a distribution has one
   * outfit for each side at most.
   */
  private static Stream<Reason.Declaration> outfits(Declaration declaration) {
    Stream<Reason.Declaration> own = Stream.empty();
    if (declaration.outfit()) {
      String name = declaration.type().display();
      boolean placed = declaration.type().record() && declaration.type().enclosing()
          .filter(each -> each.is(DISTRIBUTION))
          .isPresent();
      own = placed
          ? declaration.type().components().stream()
              .filter(component -> !worn(component.type()))
              .map(component -> new Reason.Declaration.Unworn(String.format("%s.%s", name, component.name()),
                  component.type().type().map(Declaration.Type::name).orElse(component.type().qualified())))
          : Stream.of(new Reason.Declaration.Adrift(name));
    }
    List<Declaration> outfits = declaration.outfits();
    Stream<Reason.Declaration> twinned = outfits.stream()
        .flatMap(first -> outfits.subList(outfits.indexOf(first) + 1, outfits.size()).stream()
            .filter(second -> sides(first).stream().anyMatch(sides(second)::contains))
            .<Reason.Declaration>map(second -> new Reason.Declaration.Twinned(declaration.type().display(),
                first.type().name(), second.type().name())))
        .limit(1);
    return Stream.concat(own, twinned);
  }

  /**
   * An {@code @Applies} only where something reads it: on a distribution,
   * whose own says the environments it runs in, or on a type laying out or
   * wearing something within it; and every bound a release number.
   */
  private static Stream<Reason.Declaration> applies(Declaration declaration) {
    Declaration.Type type = declaration.type();
    String name = type.display();
    Stream<Reason.Declaration> idle = type.applies().isEmpty() || type.is(DISTRIBUTION) || declaration.laid()
        ? Stream.empty()
        : Stream.of(new Reason.Declaration.Idle(name, "Applies", "nothing within it is a shape or an outfit"));
    Stream<Reason.Declaration> methods = type.methods().stream()
        .filter(method -> !method.applies().isEmpty())
        .map(method -> new Reason.Declaration.Idle(String.format("%s.%s", name, method.name()), "Applies",
            "only shapes, outfits and distributions read it"));
    Stream<Reason.Declaration> fuzzy = Stream.concat(Stream.<Declaration.Element>of(type), type.methods().stream())
        .flatMap(element -> element.applies().stream()
            .flatMap(written -> Stream.of("since", "before")
                .flatMap(key -> written.string(key).stream()
                    .filter(bound -> !bound.equals(Applies.ANY) && Applies.Region.Bounds.number(bound).isEmpty())
                    .map(bound -> new Reason.Declaration.Fuzzy(element == type
                        ? name
                        : String.format("%s.%s", name, element.name()), bound, key)))));
    return Stream.of(idle, methods, fuzzy).flatMap(refusals -> refusals);
  }

  /**
   * Whether a type is something a Cat wears: a Collar kind, or an
   * {@code Optional} or {@code List} of one.
   */
  private static boolean worn(Declaration.Use type) {
    if (WRAPPERS.contains(type.qualified())) {
      return type.arguments().size() == 1 && worn(type.arguments().getFirst());
    }
    return type.type().filter(each -> each.is(COLLAR)).isPresent();
  }

  /**
   * Returns the sides an outfit applies to: those its {@code @Applies} names,
   * or every one.
   */
  private static Set<String> sides(Declaration outfit) {
    return outfit.environments().isEmpty() ? SIDES : Set.copyOf(outfit.environments());
  }

  /**
   * Refuses {@code @Collared} inside what is one per Collar already.
   */
  private static Reason.Declaration enclosed(String name, Declaration around) {
    return new Reason.Declaration.Enclosed(name, around.type().display(), around.collar());
  }
}
