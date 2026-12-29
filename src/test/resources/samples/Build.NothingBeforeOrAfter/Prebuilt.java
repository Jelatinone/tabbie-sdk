package bad;

import cat.tabbie.sdk.moment.Build;
import cat.tabbie.sdk.moment.Moment;
import cat.tabbie.sdk.registry.Registered;
import cat.tabbie.sdk.sample.Acme;

// A moment before a build, which runs on Home before any Cat has its files
@Registered("acme:prebuilt")
interface Prebuilt extends Acme {

  interface Readying extends Prebuilt, Moment<Build> {

    @Override
    default void before(Build build) {
    }
  }
}
