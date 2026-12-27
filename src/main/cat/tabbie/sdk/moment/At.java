package cat.tabbie.sdk.moment;

import java.io.IOException;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.code.Method;
import cat.tabbie.sdk.code.Modifier;
import cat.tabbie.sdk.code.Type;
import cat.tabbie.sdk.code.Use;
import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Reason.Declaration.Fix;
import cat.tabbie.sdk.rule.Outcome;
import cat.tabbie.sdk.rule.Refused;
import cat.tabbie.sdk.rule.Requirable;
import cat.tabbie.sdk.rule.Require;
import cat.tabbie.sdk.rule.Rule;
import cat.tabbie.sdk.rule.Ruled;
import cat.tabbie.sdk.target.Applies;
import lombok.NonNull;

/**
 * Something acting at a {@link Call}, saying what core does: what a start
 * runs, or what a hold says is safe to copy. A type extends it beside what it
 * acts for, from anywhere: a distribution's own start, such as
 * {@code interface ServerStarting extends Java, At<Start>}, or content
 * changing a start it doesn't own, such as Java agents any Java server can
 * take. It applies where what it acts for does, wherever it is written,
 * narrowed by the {@code @Applies} around it, as
 * {@link Applies.Under} reads.
 *
 * <p>
 * Core hands each {@code At} at a call the call as it stands, starting empty,
 * in the order {@link Require @Require} on their types gives, and acts on what
 * the last one returns. A type extending another's {@code At} and overriding
 * {@link #at} redefines it, so only it applies. What the call says of those
 * taking it, it says with {@link Ruled @Ruled}, whose rules run here, since
 * this type's variable carries {@code @Ruled}. With nothing at a call, core
 * does what the call says.
 *
 * <p>
 * What it needs it declares as a method without a body naming its source with
 * {@code @Require}, as a {@link Moment} does.
 *
 * @param <Called> the call it acts at
 */
@Ruled({Moment.IsInterface.class, At.Takes.class, At.Acts.class, Moment.RequiresItsOwn.class,
    Moment.NeedsNamed.class, Applies.ReadsUnder.class})
public interface At<@Ruled Called extends Call> extends Requirable {

  /**
   * Acts at the call, saying what core does.
   *
   * @param call the call as it stands, empty for the first {@code At}
   * @return the call, as core carries it out
   * @throws IOException when it fails
   */
  @NonNull
  Called at(@NonNull Called call) throws IOException;

  /**
   * Gives the call each {@code At} takes, which core's plan reads. A type
   * passing {@code At}'s variable on, as a generic one does, takes none until
   * a type extending it gives one.
   */
  record Takes() implements Rule.Compile<Moment.Taking> {

    @Override
    public Outcome<Moment.Taking> process(@NonNull Element element) {
      return element instanceof Type type
          ? type.argument(At.class)
              .filter(Use.Declared.class::isInstance)
              .<Outcome<Moment.Taking>>map(call -> Outcome.of(new Moment.Taking(type, (Use.Declared) call)))
              .orElseGet(Outcome::holds)
          : Outcome.holds();
    }
  }

  /**
   * An {@code At} that is kept says what it does: it, or one it extends, has
   * {@link At#at} with a body.
   */
  @Require(Moment.IsInterface.class)
  record Acts() implements Rule.Compile.Check {

    @Override
    public Outcome.Verdict<Refused> process(@NonNull Element element) {
      return element instanceof Type type && Moment.kept(type)
          && type.lineage().stream().flatMap(each -> each.methods().stream()).noneMatch(Acts::acts)
              ? Outcome.refused(Reason.Declaration.of(Acts.class, type.display(),
                  "%s is at a call, but doesn't say what it does there: it has no at.")
                  .withFix(new Fix.Help("Override at.")))
              : Outcome.holds();
    }

    /**
     * Whether a method is an {@code At}'s {@code at} with a body.
     *
     * @param method the method
     * @return true when it is
     */
    private static boolean acts(Method method) {
      return method.modifiers().contains(Modifier.DEFAULT) && method.name().equals("at")
          && method.arguments().size() == 1 && method.declaring().is(At.class);
    }
  }
}
