package cat.tabbie.sdk.moment;

/**
 * Something core does, which a {@link Moment} acts before and after and an
 * {@link At} acts at: to a Cat, a {@link Start}, a {@link Stop}, a
 * {@link Hold} of its saving, a {@link Resume}, or a {@link Change} of a
 * document; or, on Home, a {@link Build} of a release's files. Each is a value
 * core hands over, and an {@code At} returns, carrying what it says core
 * does, such as what a start runs.
 *
 * <p>
 * What a call means for those taking it, each call says with
 * {@link cat.tabbie.sdk.rule.Ruled @Ruled}: its rules run at every moment and
 * {@code At} given it, since {@code Moment}'s and {@code At}'s type variable
 * carries {@code @Ruled}. A call with nothing at it does what its own Javadoc
 * says.
 */
public sealed interface Call permits Start, Stop, Hold, Resume, Change, Build {
}
