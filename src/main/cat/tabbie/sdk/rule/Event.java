package cat.tabbie.sdk.rule;

/**
 * Something happening to an element while tabbie runs, such as a parameter
 * about to change. A rule asks for one as a component, beside the facts it
 * takes, and names no rule for it, since none gives it: it runs not as the code
 * is read, but each time that event happens at an element it runs at. A
 * {@link cat.tabbie.sdk.moment.Moment moment}, by contrast, is something a
 * type does before or after a {@link cat.tabbie.sdk.moment.Call call}.
 *
 * <p>
 * Core hands one over with {@link Ordinance#judge(Event)}. A rule may make one
 * happen too, with {@link Outcome#happens(java.util.List)}, as the code is
 * read: a parameter's default is a change into that value. It is then judged
 * at the element it is about, and a refusal is of the element the rule
 * processed.
 *
 * <p>
 * A rule asking for one only judges. It runs each time, so nothing is kept of
 * it, and no rule could take what it gave.
 */
public interface Event extends Fact {
}
