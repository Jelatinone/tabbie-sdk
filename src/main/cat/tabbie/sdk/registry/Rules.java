package cat.tabbie.sdk.registry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cat.tabbie.sdk.catalog.Catalog;
import cat.tabbie.sdk.distribution.Distribution;
import cat.tabbie.sdk.distribution.Hold;
import cat.tabbie.sdk.distribution.Resume;
import cat.tabbie.sdk.distribution.Start;
import cat.tabbie.sdk.distribution.Stop;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.form.Form;
import cat.tabbie.sdk.form.Properties;
import cat.tabbie.sdk.metatabbie.Coat;
import cat.tabbie.sdk.metatabbie.Collar;
import cat.tabbie.sdk.metatabbie.Home;
import cat.tabbie.sdk.metatabbie.Metatabbie;
import cat.tabbie.sdk.metatabbie.Parameter;
import cat.tabbie.sdk.moment.Change;
import cat.tabbie.sdk.moment.Command;
import cat.tabbie.sdk.shape.Collared;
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

  private static final String CATALOG = Catalog.class.getCanonicalName();

  private static final String PROPERTIES = Properties.class.getCanonicalName();

  private static final String ENUM = Enum.class.getCanonicalName();

  private static final String PARAMETER = Parameter.class.getCanonicalName();

  private static final String LIST = List.class.getCanonicalName();

  private static final String WHERE = "a shape whose file keeps keys, a distribution or a Collar kind";

  private static final Map<String, String> VERBS = Map.of(Start.class.getCanonicalName(), "Start",
      Stop.class.getCanonicalName(), "Stop", Hold.class.getCanonicalName(), "Hold", Resume.class.getCanonicalName(),
      "Resume");

  private static final Map<String, String> HOOKS = Map.of(Start.Before.class.getCanonicalName(), "Start.Before",
      Start.After.class.getCanonicalName(), "Start.After", Stop.After.class.getCanonicalName(), "Stop.After");

  private static final String START = Start.class.getCanonicalName();

  private static final String HOLD = Hold.class.getCanonicalName();

  private static final String RESUME = Resume.class.getCanonicalName();

  private static final String RUNNING = Start.Running.class.getCanonicalName();

  private static final String HELD = Hold.Held.class.getCanonicalName();

  private static final String CHANGE = Change.class.getCanonicalName();

  private static final String CHANGE_AFTER = Change.After.class.getCanonicalName();

  private static final String COMMAND = Command.class.getCanonicalName();

  private static final String HOME = Home.class.getCanonicalName();

  private static final String COLLARED = Collared.class.getCanonicalName();

  private static final String METATABBIE = Metatabbie.class.getCanonicalName();

  private static final String DOCUMENT = Metatabbie.Document.class.getCanonicalName();

  private static final String OUTFIT = Coat.Outfit.class.getCanonicalName();

  private static final String OPTIONAL = Optional.class.getCanonicalName();

  private static final Map<String, String> BOXES = Map.of("boolean", "java.lang.Boolean", "byte", "java.lang.Byte",
      "short", "java.lang.Short", "int", "java.lang.Integer", "long", "java.lang.Long", "float", "java.lang.Float",
      "double", "java.lang.Double", "char", "java.lang.Character");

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
        applies(declaration), moments(declaration), commands(declaration), homes(declaration))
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
      return Optional.of(new Reason.Declaration.Torn(type.display(), "Tracked", "Untracked"));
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
   * number, the right way round; a record marks a field users set, and a
   * lone one names no key, since it is kept under the parameter's; an
   * override takes its key and bounds from the original; and no two share a
   * key.
   */
  private static Stream<Reason.Declaration> parameters(Declaration declaration) {
    Declaration.Type type = declaration.type();
    List<Declaration.Method> declared = type.record()
        ? List.of()
        : type.methods().stream().filter(method -> method.has(PARAMETER) && !method.has(CHANGE_AFTER)).toList();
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
      Optional<Declaration.Type> record = parameter.type().type().filter(Declaration.Type::record);
      if (record.isEmpty()) {
        continue;
      }
      List<Declaration.Component> set = record.get().fields();
      if (set.isEmpty()) {
        refusals.add(new Reason.Declaration.Unset(at, record.get().name()));
        continue;
      }
      if (set.size() == 1) {
        Declaration.Component lone = set.getFirst();
        String within = String.format("%s.%s", record.get().display(), lone.name());
        lone.parameter()
            .flatMap(written -> written.string("value"))
            .ifPresent(key -> refusals.add(new Reason.Declaration.Moot(within, key)));
        refusals.addAll(field(within, Declaration.Parameter.of(lone.name(), lone.type(), lone.parameter()
            .orElseThrow()), file, true));
        continue;
      }
      Map<String, List<String>> fields = file ? keys : new LinkedHashMap<>();
      for (Declaration.Component component : set) {
        String within = String.format("%s.%s", record.get().display(), component.name());
        Declaration.Parameter part = Declaration.Parameter.of(component.name(), component.type(),
            component.parameter().orElseThrow());
        refusals.addAll(field(within, part, file, true));
        fields.computeIfAbsent(part.key(), _ -> new ArrayList<>()).add(part.name());
      }
      if (!file) {
        repeated(record.get().display(), fields).ifPresent(refusals::add);
      }
    }
    repeated(name, keys).ifPresent(refusals::add);
    Map<String, List<String>> bundles = new LinkedHashMap<>();
    Stream.concat(inherited.values().stream(), declared.stream()
        .filter(method -> !inherited.containsKey(method.name()))
        .map(method -> Declaration.Parameter.of(method.name(), method.returns(),
            method.annotation(PARAMETER).orElseThrow())))
        .filter(parameter -> parameter.type().type()
            .filter(each -> each.record() && each.methods().stream().anyMatch(method -> method.has(COMMAND)))
            .isPresent())
        .forEach(parameter -> bundles.computeIfAbsent(parameter.type().qualified(), _ -> new ArrayList<>())
            .add(parameter.name()));
    bundles.entrySet().stream()
        .filter(entry -> entry.getValue().size() > 1)
        .findFirst()
        .ifPresent(entry -> refusals.add(new Reason.Declaration.Paired(name,
            entry.getKey().substring(entry.getKey().lastIndexOf('.') + 1), entry.getValue().get(0),
            entry.getValue().get(1))));
    return refusals.stream();
  }

  /**
   * A distribution's verbs, one of each, with its hold resumed; hooks on a
   * distribution, a shape, a Collar kind or a record, the last public, void or
   * a guard, each guard
   * stated and never overridden; change methods watching a parameter here or
   * in what the type extends; and every argument one Tabbie hands over, from
   * the moment's own scope.
   */
  private static Stream<Reason.Declaration> moments(Declaration declaration) {
    Declaration.Type type = declaration.type();
    String name = type.display();
    boolean shape = declaration.kind().isPresent();
    boolean distribution = !shape && type.is(DISTRIBUTION);
    boolean record = type.record();
    boolean hooked = shape || distribution || type.is(COLLAR) || record;
    List<Reason.Declaration> refusals = new ArrayList<>();
    Map<String, List<String>> verbs = new LinkedHashMap<>();
    for (Declaration.Method method : type.methods()) {
      String at = String.format("%s.%s", name, method.name());
      for (Map.Entry<String, String> verb : VERBS.entrySet()) {
        if (!method.has(verb.getKey())) {
          continue;
        }
        if (!distribution) {
          refusals.add(new Reason.Declaration.Displaced(at, verb.getValue(), "a distribution"));
          continue;
        }
        verbs.computeIfAbsent(verb.getValue(), _ -> new ArrayList<>()).add(method.name());
        String returns = verb.getKey().equals(START) ? RUNNING : verb.getKey().equals(HOLD) ? HELD : "void";
        if (!method.defaulted() || !method.returns().qualified().equals(returns)) {
          refusals.add(new Reason.Declaration.Unfit(at, verb.getValue(), String.format(
              "is a default method of the distribution returning %s", returns.equals("void")
                  ? "nothing"
                  : returns.substring(returns.lastIndexOf('.', returns.lastIndexOf('.') - 1) + 1))));
        }
        refusals.addAll(arguments(at, method, declaration));
      }
      for (Map.Entry<String, String> hook : HOOKS.entrySet()) {
        if (!method.has(hook.getKey())) {
          continue;
        }
        if (!hooked) {
          refusals.add(new Reason.Declaration.Displaced(at, hook.getValue(),
              "a distribution, a shape, a Collar kind or a record"));
          continue;
        }
        if (record && !method.exposed()) {
          refusals.add(new Reason.Declaration.Shy(at, hook.getValue()));
          continue;
        }
        String returns = method.returns().qualified();
        boolean placed = record ? method.instance() : method.defaulted();
        if (!placed || !returns.equals("void") && !returns.equals("boolean")) {
          refusals.add(new Reason.Declaration.Unfit(at, hook.getValue(), String.format(
              "is %s returning nothing, or a boolean as a guard", record ? "an instance method" : "a default method")));
        } else if (returns.equals("boolean") && method.statement().isEmpty()) {
          refusals.add(new Reason.Declaration.Unstated(at));
        }
        refusals.addAll(arguments(at, method, declaration));
      }
      if (method.has(CHANGE_AFTER)) {
        refusals.addAll(change(at, method, declaration));
      }
    }
    verbs.entrySet().stream()
        .filter(entry -> entry.getValue().size() > 1)
        .findFirst()
        .ifPresent(entry -> refusals.add(new Reason.Declaration.Rival(name, entry.getKey(), entry.getValue().get(0),
            entry.getValue().get(1))));
    if (distribution && verbs.containsKey("Hold") && !resumes(type)) {
      refusals.add(new Reason.Declaration.Unresumed(name));
    }
    type.methods().forEach(method -> guards(type.supertypes()).stream()
        .filter(guard -> guard.method().name().equals(method.name())
            && qualified(guard.method().arguments()).equals(qualified(method.arguments())))
        .findFirst()
        .ifPresent(guard -> refusals.add(new Reason.Declaration.Overridden(String.format("%s.%s", name,
            method.name()), String.format("%s.%s", guard.owner().display(), guard.method().name())))));
    return refusals.stream();
  }

  /**
   * A change method names, with {@code @Parameter}, a parameter its type
   * declares or inherits, and is a void default method taking one change of
   * that parameter's type.
   */
  private static List<Reason.Declaration> change(String at, Declaration.Method method, Declaration declaration) {
    Optional<String> key = method.annotation(PARAMETER).flatMap(written -> written.string("value"));
    if (key.isEmpty()) {
      return List.of(new Reason.Declaration.Displaced(at, "Change.After",
          "a method carrying the @Parameter of the parameter it watches"));
    }
    Optional<Declaration.Parameter> watched = Stream.concat(declaration.parameters().stream(),
        declaration.inherited().stream())
        .filter(parameter -> parameter.key().equals(key.get()))
        .findFirst();
    if (watched.isEmpty()) {
      return List.of(new Reason.Declaration.Unmatched(at, key.get()));
    }
    String value = BOXES.getOrDefault(watched.get().type().qualified(), watched.get().type().qualified());
    List<Declaration.Use> arguments = method.arguments();
    boolean fits = method.defaulted() && method.returns().qualified().equals("void") && arguments.size() == 1
        && arguments.getFirst().qualified().equals(CHANGE) && arguments.getFirst().arguments().size() == 1
        && arguments.getFirst().arguments().getFirst().qualified().equals(value);
    return fits
        ? List.of()
        : List.of(new Reason.Declaration.Unfit(at, "Change.After", String.format(
            "is a void default method taking one Change<%s>", value.substring(value.lastIndexOf('.') + 1))));
  }

  /**
   * Each argument of a verb or hook is one Tabbie hands over: a shape, an
   * outfit, or a record the code keeps, as a {@code Metatabbie.Document} or an
   * {@code Optional}, from the moment's own scope.
   */
  private static List<Reason.Declaration> arguments(String at, Declaration.Method method, Declaration declaration) {
    List<Reason.Declaration> refusals = new ArrayList<>();
    for (Declaration.Use argument : method.arguments()) {
      boolean wrapped = argument.qualified().equals(DOCUMENT) || argument.qualified().equals(OPTIONAL);
      Optional<Declaration.Type> reached = wrapped
          ? argument.arguments().stream().findFirst().flatMap(Declaration.Use::type)
          : argument.type();
      boolean handed = reached.filter(each -> wrapped
          ? each.record() && each.is(METATABBIE)
          : new Declaration(each).kind().isPresent() || each.is(OUTFIT)).isPresent();
      if (!handed) {
        refusals.add(new Reason.Declaration.Unbound(at, argument.type().map(Declaration.Type::name)
            .orElse(argument.qualified())));
        continue;
      }
      if (reached.get().is(OUTFIT)) {
        continue;
      }
      Declaration.Type owner = top(reached.get());
      Declaration.Type own = top(declaration.type());
      if (!own.is(owner.qualified())) {
        refusals.add(new Reason.Declaration.Snoop(at, reached.get().display(), owner.display()));
      }
    }
    return refusals;
  }

  /**
   * A command is a public method of a bundle returning its replacement, each
   * argument taking words.
   */
  private static Stream<Reason.Declaration> commands(Declaration declaration) {
    Declaration.Type type = declaration.type();
    List<Reason.Declaration> refusals = new ArrayList<>();
    for (Declaration.Method method : type.methods()) {
      if (!method.has(COMMAND)) {
        continue;
      }
      String at = String.format("%s.%s", type.display(), method.name());
      if (!type.record()) {
        refusals.add(new Reason.Declaration.Displaced(at, "Command", "a bundle, the record a parameter returns"));
        continue;
      }
      if (!method.exposed() || !method.returns().qualified().equals(type.qualified())) {
        refusals.add(new Reason.Declaration.Unfit(at, "Command", String.format(
            "is public and returns the %s it replaces", type.name())));
      }
      List<Declaration.Use> arguments = method.arguments();
      for (int index = 0; index < arguments.size(); index++) {
        Declaration.Use argument = arguments.get(index);
        boolean last = index == arguments.size() - 1;
        Optional<Declaration.Use> word = argument.qualified().equals(OPTIONAL) || argument.qualified().equals(LIST)
            && last
            ? argument.arguments().stream().findFirst()
            : Optional.of(argument);
        boolean worded = word.filter(each -> worded(each, true, true)
            && each.type().filter(Declaration.Type::record).isEmpty()).isPresent();
        if (!worded) {
          refusals.add(new Reason.Declaration.Unworded(String.format("%s's argument %d", at, index + 1),
              argument.type().map(Declaration.Type::name).orElse(argument.qualified()), false));
        }
      }
    }
    return refusals.stream();
  }

  /**
   * {@code @Home} only on a record the code keeps, and never beside
   * {@code @Collared} or {@code @Untracked}.
   */
  private static Stream<Reason.Declaration> homes(Declaration declaration) {
    Declaration.Type type = declaration.type();
    if (!type.has(HOME)) {
      return Stream.empty();
    }
    if (!declaration.metatabbie()) {
      return Stream.of(new Reason.Declaration.Displaced(type.display(), "Home", "a record the code keeps"));
    }
    return Stream.of(COLLARED, UNTRACKED)
        .filter(type::has)
        .<Reason.Declaration>map(other -> new Reason.Declaration.Torn(type.display(), "Home",
            other.substring(other.lastIndexOf('.') + 1)))
        .limit(1);
  }

  /**
   * Whether a type or one it extends declares a resume.
   */
  private static boolean resumes(Declaration.Type type) {
    return type.methods().stream().anyMatch(method -> method.has(RESUME))
        || type.supertypes().stream().anyMatch(Rules::resumes);
  }

  /**
   * Lists the guards the types given and every type they extend declare.
   */
  private static List<Guard> guards(List<Declaration.Type> types) {
    List<Guard> found = new ArrayList<>();
    for (Declaration.Type each : types) {
      each.methods().stream()
          .filter(method -> HOOKS.keySet().stream().anyMatch(method::has)
              && method.returns().qualified().equals("boolean"))
          .forEach(method -> found.add(new Guard(each, method)));
      found.addAll(guards(each.supertypes()));
    }
    return found;
  }

  /**
   * Names the types of a method's arguments.
   */
  private static List<String> qualified(List<Declaration.Use> arguments) {
    return arguments.stream().map(Declaration.Use::qualified).toList();
  }

  /**
   * Finds the outermost type a type is written in, itself when it is
   * top-level.
   */
  private static Declaration.Type top(Declaration.Type type) {
    return type.enclosing().map(Rules::top).orElse(type);
  }

  /**
   * A guard, with the type declaring it.
   *
   * @param owner  the type declaring it
   * @param method the guard
   */
  private record Guard(Declaration.Type owner, Declaration.Method method) {
  }

  /**
   * A parameter, or a record's field, has a type a parameter can be, and is
   * bounded only as a number, the right way round.
   */
  private static List<Reason.Declaration> field(String at, Declaration.Parameter parameter, boolean file,
      boolean within) {
    List<Reason.Declaration> refusals = new ArrayList<>();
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
   * or an enum; a record with one field users set, anywhere its field can
   * be; a bundle, but within none; or, outside a file, a list of those.
   */
  private static boolean worded(Declaration.Use type, boolean file, boolean within) {
    if (plain(type)) {
      return true;
    }
    if (type.qualified().equals(LIST)) {
      return !file && type.arguments().size() == 1 && worded(type.arguments().getFirst(), false, within);
    }
    Optional<Declaration.Type> record = type.type().filter(Declaration.Type::record);
    if (record.isPresent() && record.get().fields().size() == 1) {
      Declaration.Use lone = record.get().fields().getFirst().type();
      return plain(lone) || !file && lone.qualified().equals(LIST) && lone.arguments().size() == 1
          && plain(lone.arguments().getFirst());
    }
    return !within && record.isPresent();
  }

  /**
   * Whether a type is a string, a number, a boolean or an enum.
   */
  private static boolean plain(Declaration.Use type) {
    return WORDED.contains(type.qualified()) || type.type().filter(each -> each.is(ENUM)).isPresent();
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
   * whose own says the environments it runs in, on a type laying out or
   * wearing something within it, or on a moment; bounds read in the line a
   * {@code @Catalog} on the declaration or a type around it names; and a
   * {@code @Catalog} only on a distribution or around a bound.
   */
  private static Stream<Reason.Declaration> applies(Declaration declaration) {
    Declaration.Type type = declaration.type();
    String name = type.display();
    Stream<Reason.Declaration> idle = type.applies().isEmpty() || type.is(DISTRIBUTION) || declaration.laid()
        ? Stream.empty()
        : Stream.of(new Reason.Declaration.Idle(name, "Applies", "nothing within it is a shape or an outfit"));
    Stream<Reason.Declaration> methods = type.methods().stream()
        .filter(method -> !method.applies().isEmpty())
        .filter(method -> Stream.of(VERBS.keySet().stream(), HOOKS.keySet().stream(), Stream.of(CHANGE_AFTER))
            .flatMap(each -> each)
            .noneMatch(method::has))
        .map(method -> new Reason.Declaration.Idle(String.format("%s.%s", name, method.name()), "Applies",
            "it is no moment, such as @Start"));
    Stream<Reason.Declaration> uncatalogued = catalogued(type)
        ? Stream.empty()
        : Stream.concat(Stream.<Declaration.Element>of(type), type.methods().stream())
            .filter(element -> element.applies().stream().anyMatch(Rules::bounded))
            .map(element -> new Reason.Declaration.Uncatalogued(element == type
                ? name
                : String.format("%s.%s", name, element.name())));
    Stream<Reason.Declaration> unread = type.has(CATALOG) && !type.is(DISTRIBUTION) && !bounds(type)
        ? Stream.of(new Reason.Declaration.Idle(name, "Catalog",
            "it isn't a distribution, and nothing within it bounds versions"))
        : Stream.empty();
    return Stream.of(idle, methods, uncatalogued, unread).flatMap(refusals -> refusals);
  }

  /**
   * Whether an {@code @Applies} bounds versions: names a {@code since} or a
   * {@code before} other than {@link Applies#ANY}.
   *
   * @param written the {@code @Applies} as written
   * @return true when it does
   */
  private static boolean bounded(Declaration.Values written) {
    return Stream.of("since", "before")
        .flatMap(key -> written.string(key).stream())
        .anyMatch(bound -> !bound.equals(Applies.ANY));
  }

  /**
   * Whether a type, one of its methods, or a type nested in it bounds
   * versions.
   *
   * @param type the type
   * @return true when something within it does
   */
  private static boolean bounds(Declaration.Type type) {
    return Stream.concat(Stream.<Declaration.Element>of(type), type.methods().stream())
        .anyMatch(element -> element.applies().stream().anyMatch(Rules::bounded))
        || type.nested().stream().anyMatch(Rules::bounds);
  }

  /**
   * Whether a type, or one it is nested in, carries {@code @Catalog}, naming
   * the line bounds within it are read in.
   *
   * @param type the type
   * @return true when one does
   */
  private static boolean catalogued(Declaration.Type type) {
    return type.has(CATALOG) || type.enclosing().filter(Rules::catalogued).isPresent();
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
