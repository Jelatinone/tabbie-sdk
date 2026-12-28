/**
 * What happens to a Cat, and when its declarations act. A
 * {@link cat.tabbie.sdk.moment.Call} is something core does: a
 * {@link cat.tabbie.sdk.moment.Start}, a {@link cat.tabbie.sdk.moment.Stop}, a
 * {@link cat.tabbie.sdk.moment.Hold}, a {@link cat.tabbie.sdk.moment.Resume}
 * or a {@link cat.tabbie.sdk.moment.Change} of a Cat, or, on Home, a
 * {@link cat.tabbie.sdk.moment.Build} of a release's files. A
 * {@link cat.tabbie.sdk.moment.Moment} acts before and after one, and an
 * {@link cat.tabbie.sdk.moment.At} at it, saying what core does. A
 * {@link cat.tabbie.sdk.moment.Command} is something users run by its word,
 * changing the document it is nested in, and
 * {@link cat.tabbie.sdk.moment.Help @Help} says what it does.
 */
package cat.tabbie.sdk.moment;
