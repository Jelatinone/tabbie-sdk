package cat.tabbie.sdk.moment;

/**
 * Resumes a running Cat's saving after a {@link Hold}, such as by typing Java's
 * {@code save-on}. Core always resumes a hold that held. With nothing at it,
 * a resume does nothing.
 */
public record Resume() implements Call {
}
