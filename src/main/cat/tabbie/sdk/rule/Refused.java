package cat.tabbie.sdk.rule;

import cat.tabbie.sdk.code.Element;
import cat.tabbie.sdk.failure.Reason;
import lombok.NonNull;

/**
 * An element a rule refused, and why. Any rule may refuse, so no rule reads
 * these: they come out of an {@link Ordinance} for the compiler to report, or
 * for the registry to leave the module out.
 *
 * @param about  the element
 * @param rule   the rule refusing it
 * @param reason why, with how to put it right
 */
public record Refused(
    @NonNull Element about,
    @NonNull Class<?> rule,
    @NonNull Reason reason) implements Fact {
}
