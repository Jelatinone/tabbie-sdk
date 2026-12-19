package cat.tabbie.sdk.code;

/**
 * A module, with the annotations written on its declaration. Code on the
 * class path is in the unnamed module, whose name is empty.
 */
public sealed interface Module extends Element permits Compile.OfModule, Runtime.OfModule {
}
