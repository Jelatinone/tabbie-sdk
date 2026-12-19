package cat.tabbie.sdk.rule;

/**
 * Something happening to an element while tabbie runs, such as a parameter
 * about to change. A rule asks for one as a component, beside the facts it
 * takes, and names no rule for it, since none gives it: it runs not as the code
 * is read, but each time that moment happens at an element it runs at.
 *
 * <p>
 * Core hands one over with {@link Ordinance#judge(Moment)}. A rule may give one
 * too, as a fact, for something that happens as the code is read: a parameter's
 * default is a change into that value. It is then judged at the element it is
 * about, and a refusal is of the element the rule gave it at.
 *
 * <p>
 * A rule asking for one only judges. It runs each time, so nothing is kept of
 * it, and no rule could take what it gave.
 */
public interface Moment extends Fact {
}
