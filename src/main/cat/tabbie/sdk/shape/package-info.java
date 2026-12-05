/**
 * Shapes: the files and folders a registered type says something about,
 * declared as nested interfaces. {@link cat.tabbie.sdk.shape.Shaped} names a
 * shape's path and kind, and {@link cat.tabbie.sdk.shape.Collared},
 * {@link cat.tabbie.sdk.shape.Tracked} and
 * {@link cat.tabbie.sdk.shape.Untracked} say how it is kept. The registry
 * reads each as a {@link cat.tabbie.sdk.registry.Declaration} and checks it by
 * the SDK's {@link cat.tabbie.sdk.registry.Rule rules}.
 */
package cat.tabbie.sdk.shape;
