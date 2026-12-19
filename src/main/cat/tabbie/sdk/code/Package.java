package cat.tabbie.sdk.code;

/**
 * A package, with the annotations written on its {@code package-info}. Its
 * parent is its module.
 */
public sealed interface Package extends Element permits Compile.OfPackage, Runtime.OfPackage {
}
