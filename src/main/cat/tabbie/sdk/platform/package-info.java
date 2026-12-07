/**
 * Machines and processes, described rather than touched. A {@link Machine} is
 * where a Cat runs, as core gives it to an extension's code, and a
 * {@link Resource}, such as a {@link Port}, is something a Cat takes from it
 * and looks after itself. An {@link Execution} is a declarative run of a
 * program.
 *
 * <p>
 * Nothing in this package runs a program; executors bind these descriptions to
 * physical paths and processes.
 */
package cat.tabbie.sdk.platform;
