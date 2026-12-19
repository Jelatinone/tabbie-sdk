/**
 * Facts about code, and the rules giving them. An annotation or type names its
 * rules with {@link cat.tabbie.sdk.rule.Ruled}. Each
 * {@link cat.tabbie.sdk.rule.Rule} is a record processing the elements it is
 * named for, and what follows is an {@link cat.tabbie.sdk.rule.Outcome}: a
 * {@link cat.tabbie.sdk.rule.Fact} other rules may take, a refusal saying what
 * is wrong and how to put it right, or nothing. A rule taking a fact says which
 * rule gives it with {@link cat.tabbie.sdk.rule.Require}.
 *
 * <p>
 * An {@link cat.tabbie.sdk.rule.Ordinance} reads a module's code together, or
 * every loaded module's, and interprets each rule once, after those it
 * requires, so all it keeps is what the rules gave and refused.
 */
package cat.tabbie.sdk.rule;
