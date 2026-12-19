/**
 * Code as tabbie reads it: one sealed model of what a module declares, read
 * alike by the compiler while the module compiles and by reflection once it
 * loads. It mirrors Java and knows nothing of tabbie. A reader gives only
 * facts, what it alone can know, such as a type's kind, its flags and its
 * members; everything else is worked out from them once, in the model.
 */
package cat.tabbie.sdk.code;
