/**
 * Rules, and the walk that runs them. An annotation or type names its rules
 * with {@link cat.tabbie.sdk.rule.Ruled}; each {@link cat.tabbie.sdk.rule.Rule}
 * is a record of what it reads, and declares its part of processing as an
 * {@link cat.tabbie.sdk.rule.Outcome}: nothing, a part other rules read, or a
 * refusal saying what is wrong and how to put it right. A compile rule is
 * about the declaration alone, and runs while a module compiles and again as
 * it loads; a runtime rule needs what only a running tabbie hands it.
 * {@link cat.tabbie.sdk.rule.Ruling} finds the rules a type is under and runs
 * them, working out each outcome once.
 */
package cat.tabbie.sdk.rule;
