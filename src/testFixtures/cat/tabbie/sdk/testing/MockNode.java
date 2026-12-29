package cat.tabbie.sdk.testing;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.StampedLock;

import cat.tabbie.sdk.failure.Reason;
import cat.tabbie.sdk.failure.Refusal;
import cat.tabbie.sdk.failure.Violation;
import cat.tabbie.sdk.tree.Address;
import cat.tabbie.sdk.tree.Describe;
import cat.tabbie.sdk.tree.Lease;
import cat.tabbie.sdk.tree.Node;
import cat.tabbie.sdk.tree.Rule;
import cat.tabbie.sdk.tree.Shape;
import cat.tabbie.sdk.tree.Source;
import cat.tabbie.sdk.tree.State;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;

/**
 * A node of a tree held in memory, for tests: a {@link Node} whose tree is
 * nothing but its nodes, as a workspace's nodes are views of its files. Each
 * node is a view of one place, equal to every other view of it, so a change
 * carried out through one shows through all of them at once.
 *
 * <p>
 * A test lays out what is there before its work runs:
 * {@link Directory#hold(Source.File...) files},
 * {@link Directory#hold() directories}, {@link #other() something else}, and
 * the {@link #declare(Rule...) rules} at each place. That is setup, not work,
 * so it asks no permission. Everything else goes through {@link Node}'s own
 * API, and the leases keep {@link Lease}'s contract whole: each operation
 * checks its permission first; read leases on a path share it, and a write
 * lease holds it alone, so a second lease waits until the first closes; and
 * nothing but closing again is usable once closed.
 *
 * <p>
 * A new tree's root allows everything, so a test narrows the places its work
 * is about. The tree is safe for concurrent use, as a workspace's nodes are.
 */
public sealed interface MockNode permits MockNode.File, MockNode.Directory {

  /**
   * Gives the root of a new tree, empty, allowing everything.
   *
   * @return the root, at the root address
   */
  static MockNode.Directory root() {
    return new Directory(new Tree(), Address.root());
  }

  /**
   * Returns the tree this node is a view of.
   *
   * @return the tree
   */
  @NonNull
  Tree tree();

  /**
   * Declares the rules at this place, in place of any it had, as core
   * composes them for a root.
   *
   * @param rules the rules, none to declare nothing here
   * @return this node
   */
  @NonNull
  MockNode declare(@NonNull Rule... rules);

  /**
   * Puts something here that is neither a file nor a directory, such as a
   * link, whose state is {@link State.Other}. Directories missing above it are
   * made.
   *
   * @return this node
   * @throws IllegalArgumentException when this is the root, something lies
   *                                  beneath this place, or something other
   *                                  than a directory lies above it
   */
  @NonNull
  MockNode other();

  /**
   * A file of a tree held in memory, there or not, leased by reading or
   * writing its bytes in place.
   *
   * @param tree    the tree
   * @param address where it is, beneath the root
   */
  record File(@NonNull Tree tree, @NonNull Address address) implements MockNode, Node.File {

    /**
     * Checks the file lies beneath the root.
     *
     * @throws IllegalArgumentException when the address is the root's
     */
    public File {
      if (address.isRoot()) {
        throw new IllegalArgumentException("A file lies beneath the root, never in its place.");
      }
    }

    @Override
    public Optional<Node.Directory> parent() {
      return address.parent().map(above -> new Directory(tree, above));
    }

    @Override
    public State state() {
      return tree.state(address);
    }

    @Override
    public Set<Rule> rules() {
      return tree.rules(address);
    }

    @Override
    public Describe describe() throws Refusal {
      return tree.describe(address);
    }

    @Override
    public Lease.Read read() {
      return tree.read(address);
    }

    @Override
    public Lease.Write write() {
      return tree.write(address);
    }

    @Override
    public MockNode.File declare(@NonNull Rule... rules) {
      tree.declare(address, rules);
      return this;
    }

    @Override
    public MockNode.File other() {
      tree.other(address);
      return this;
    }
  }

  /**
   * A directory of a tree held in memory, there or not, such as its root.
   *
   * @param tree    the tree
   * @param address where it is, the root address for the root
   */
  record Directory(@NonNull Tree tree, @NonNull Address address) implements MockNode, Node.Directory {

    @Override
    public Optional<Node.Directory> parent() {
      return address.parent().map(above -> new Directory(tree, above));
    }

    @Override
    public State state() {
      return tree.state(address);
    }

    @Override
    public Set<Rule> rules() {
      return tree.rules(address);
    }

    @Override
    public List<Node> children() {
      return tree.children(address);
    }

    @Override
    public MockNode.File file(@NonNull Address tail) {
      if (tail.isRoot()) {
        throw new IllegalArgumentException("A file lies beneath a directory, never in its place.");
      }
      return new File(tree, address.resolve(tail));
    }

    @Override
    public MockNode.File file(@NonNull String... names) {
      return file(Address.of(names));
    }

    @Override
    public MockNode.Directory directory(@NonNull Address tail) {
      return new Directory(tree, address.resolve(tail));
    }

    @Override
    public MockNode.Directory directory(@NonNull String... names) {
      return directory(Address.of(names));
    }

    /**
     * Puts files beneath this directory, each under its own name, in place of
     * any file there. This directory, and any missing above it, are made.
     *
     * @param files the files
     * @return this directory
     * @throws IllegalArgumentException when something other than a directory
     *                                  is here or above, or something other
     *                                  than a file is where a file goes
     */
    public MockNode.Directory hold(@NonNull Source.File... files) {
      tree.hold(address, List.of(files));
      return this;
    }

    /**
     * Makes this directory, empty if nothing was beneath it, with any missing
     * above it.
     *
     * @return this directory
     * @throws IllegalArgumentException when something other than a directory
     *                                  is here or above
     */
    public MockNode.Directory hold() {
      return hold(new Source.File[0]);
    }

    @Override
    public MockNode.Directory declare(@NonNull Rule... rules) {
      tree.declare(address, rules);
      return this;
    }

    @Override
    public MockNode.Directory other() {
      tree.other(address);
      return this;
    }
  }

  /**
   * The places of a tree held in memory, with the rules at each and the locks
   * its leases hold, which its nodes are views of. Its root is always a
   * directory, allowing everything until a test declares otherwise.
   */
  @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
  final class Tree {

    Map<Address, Placed> places = new LinkedHashMap<>();

    Map<Address, Set<Rule>> rules = new LinkedHashMap<>(Map.of(Address.root(), Set.of(Rule.Permission.values())));

    Map<Address, StampedLock> locks = new LinkedHashMap<>();

    /**
     * Makes an empty tree, its root allowing everything.
     */
    private Tree() {
    }

    /**
     * Returns what is at a place now: nothing beneath something other than a
     * directory.
     *
     * @param address the place
     * @return its state
     */
    synchronized State state(@NonNull Address address) {
      if (address.isRoot()) {
        return new State.Directory();
      }
      if (blocked(address).isPresent()) {
        return new State.Absent();
      }
      return switch (places.get(address)) {
        case null -> new State.Absent();
        case Placed.Folder _ -> new State.Directory();
        case Placed.Bytes bytes -> new State.File(Describe.of(address.fileName().orElseThrow(), bytes.content(),
            new File(this, address)));
        case Placed.Other _ -> new State.Other();
      };
    }

    /**
     * Returns the rules declared at a place.
     *
     * @param address the place
     * @return the rules, empty where none is declared
     */
    synchronized Set<Rule> rules(@NonNull Address address) {
      return rules.getOrDefault(address, Set.of());
    }

    /**
     * Declares the rules at a place, in place of any it had.
     *
     * @param address the place
     * @param given   the rules
     */
    synchronized void declare(@NonNull Address address, @NonNull Rule... given) {
      rules.put(address, Set.copyOf(List.of(given)));
    }

    /**
     * Lists what is directly beneath a directory, in the order it was put
     * there.
     *
     * @param directory the directory
     * @return the nodes, empty when no directory is there
     */
    synchronized List<Node> children(@NonNull Address directory) {
      if (!(state(directory) instanceof State.Directory)) {
        return List.of();
      }
      return places.entrySet().stream()
          .filter(entry -> entry.getKey().parent().equals(Optional.of(directory)))
          .<Node>map(entry -> entry.getValue() instanceof Placed.Folder
              ? new Directory(this, entry.getKey())
              : new File(this, entry.getKey()))
          .toList();
    }

    /**
     * Describes the file at a place, bound to its node.
     *
     * @param address the place
     * @return the description
     * @throws Refusal with {@link Reason.Place.Missing} when nothing is there,
     *                 or {@link Reason.Place.Occupied} when something other
     *                 than a file is there or above
     */
    synchronized Describe describe(@NonNull Address address) throws Refusal {
      return Describe.of(address.fileName().orElseThrow(), content(address), new File(this, address));
    }

    /**
     * Leases the file at a place for reading, waiting while it is leased for
     * writing.
     *
     * @param address the place
     * @return the lease
     */
    Lease.Read read(@NonNull Address address) {
      StampedLock lock = lock(address);
      return new Reading(this, address, lock, lock.readLock());
    }

    /**
     * Leases the file at a place for writing, waiting while it is leased at
     * all.
     *
     * @param address the place
     * @return the lease
     */
    Lease.Write write(@NonNull Address address) {
      StampedLock lock = lock(address);
      return new Writing(this, address, lock, lock.writeLock());
    }

    /**
     * Makes a directory, with any missing above it, and puts files beneath
     * it, each under its own name, in place of any file there.
     *
     * @param directory the directory
     * @param files     the files
     * @throws IllegalArgumentException when something other than a directory
     *                                  is at the directory or above, or
     *                                  something other than a file is where a
     *                                  file goes
     */
    synchronized void hold(@NonNull Address directory, @NonNull List<Source.File> files) {
      if (!directory.isRoot()) {
        place(directory, new Placed.Folder());
      }
      files.forEach(file -> place(directory.resolve(file.name()), new Placed.Bytes(file.content())));
    }

    /**
     * Puts something at a place that is neither a file nor a directory.
     *
     * @param address the place
     * @throws IllegalArgumentException when it is the root, or something is
     *                                  there or above
     */
    synchronized void other(@NonNull Address address) {
      if (address.isRoot()) {
        throw new IllegalArgumentException("The root is a directory, always.");
      }
      place(address, new Placed.Other());
    }

    /**
     * Puts something at a place, as a test lays a tree out, making the
     * directories missing above it. A place keeps its kind: a file's bytes
     * may be held again, and a directory made again, but nothing turns into
     * something else.
     *
     * @param address the place, beneath the root
     * @param placed  what it holds
     * @throws IllegalArgumentException when something other than a directory
     *                                  lies above, or the place holds
     *                                  something of another kind
     */
    private void place(Address address, Placed placed) {
      Optional<Address> above = blocked(address);
      if (above.isPresent()) {
        throw new IllegalArgumentException(String.format("%s lies beneath %s, which isn't a directory.",
            address.shown(), above.get().shown()));
      }
      Placed held = places.get(address);
      if (held != null && held.getClass() != placed.getClass()) {
        throw new IllegalArgumentException(String.format("%s holds %s already, so it can't hold %s.",
            address.shown(), held.kind(), placed.kind()));
      }
      folders(address);
      places.put(address, placed);
    }

    /**
     * Checks that a write lease may put a file at a place: the permission
     * first, then the way there.
     *
     * @param address the place
     * @throws Violation with {@link Reason.Place.Denied} when the file isn't
     *                   editable, or, where nothing is, creatable
     * @throws Refusal   with {@link Reason.Place.Occupied} when something
     *                   other than a file is here, something other than a
     *                   directory lies above, or a name on the way differs only
     *                   by case from one beside it
     */
    synchronized void clear(@NonNull Address address) throws Refusal {
      State here = state(address);
      permit(address, here instanceof State.File ? Rule.Permission.EDITABLE : Rule.Permission.CREATABLE);
      switch (here) {
        case State.File _ -> {
          return;
        }
        case State.Directory _, State.Other _ -> throw new Refusal(new Reason.Place.Occupied(address, here));
        case State.Absent _ -> {
        }
      }
      Optional<Address> above = blocked(address);
      if (above.isPresent()) {
        throw new Refusal(new Reason.Place.Occupied(address, above.get(), state(above.get())));
      }
      for (Address step = address; !step.isRoot(); step = step.parent().orElseThrow()) {
        if (!step.equals(address) && places.containsKey(step)) {
          return;
        }
        Address way = step;
        Optional<Address> beside = places.keySet().stream()
            .filter(other -> other.parent().equals(way.parent()) && !other.equals(way)
                && other.fileName().orElseThrow().equalsIgnoreCase(way.fileName().orElseThrow()))
            .findFirst();
        if (beside.isPresent()) {
          throw new Refusal(new Reason.Place.Occupied(address, beside.get(), state(beside.get())));
        }
      }
    }

    /**
     * Writes a file's bytes at a place, making the directories missing above
     * it, which stay.
     *
     * @param address the place
     * @param bytes   the bytes
     * @return what the file held before, bound to bytes kept for it, or empty
     *         when it was created
     */
    synchronized Optional<Describe> store(@NonNull Address address, byte @NonNull [] bytes) {
      folders(address);
      Placed before = places.put(address, new Placed.Bytes(bytes.clone()));
      return before instanceof Placed.Bytes held
          ? Optional.of(Source.of(address.fileName().orElseThrow(), held.content()).describe())
          : Optional.empty();
    }

    /**
     * Deletes the file at a place, leaving the directories above it.
     *
     * @param address the place
     * @return what it held, bound to bytes kept for it
     * @throws Violation with {@link Reason.Place.Denied} when it isn't
     *                   deletable
     * @throws Refusal   with {@link Reason.Place.Missing} when nothing is
     *                   there, or {@link Reason.Place.Occupied} when something
     *                   other than a file is
     */
    synchronized Describe delete(@NonNull Address address) throws Refusal {
      permit(address, Rule.Permission.DELETABLE);
      byte[] before = content(address);
      places.remove(address);
      return Source.of(address.fileName().orElseThrow(), before).describe();
    }

    /**
     * Returns the bytes of the file at a place, as a read lease reads them,
     * checking it may be read first.
     *
     * @param address the place
     * @return the bytes, never to be changed
     * @throws Violation with {@link Reason.Place.Denied} when it isn't
     *                   readable
     * @throws Refusal   as {@link #describe(Address)} refuses
     */
    synchronized byte[] readable(@NonNull Address address) throws Refusal {
      permit(address, Rule.Permission.READABLE);
      return content(address);
    }

    /**
     * Throws when a permission doesn't hold at a place.
     *
     * @param address    the place
     * @param permission the permission
     * @throws Violation with {@link Reason.Place.Denied} when it doesn't
     */
    private void permit(Address address, Rule.Permission permission) {
      if (!new File(this, address).permits(permission)) {
        throw new Violation(new Reason.Place.Denied(address, permission));
      }
    }

    /**
     * Returns the bytes of the file at a place.
     *
     * @param address the place
     * @return the bytes
     * @throws Refusal as {@link #describe(Address)} refuses
     */
    private byte[] content(Address address) throws Refusal {
      Optional<Address> above = blocked(address);
      if (above.isPresent()) {
        throw new Refusal(new Reason.Place.Occupied(address, above.get(), state(above.get())));
      }
      return switch (places.get(address)) {
        case null -> throw new Refusal(new Reason.Place.Missing(address));
        case Placed.Bytes bytes -> bytes.content();
        case Placed.Folder _ -> throw new Refusal(new Reason.Place.Occupied(address, new State.Directory()));
        case Placed.Other _ -> throw new Refusal(new Reason.Place.Occupied(address, new State.Other()));
      };
    }

    /**
     * Finds the highest place above an address holding something other than
     * a directory, beneath which nothing lies.
     *
     * @param address the place
     * @return the place above, or empty when only directories are
     */
    private Optional<Address> blocked(Address address) {
      Optional<Address> found = Optional.empty();
      for (Optional<Address> above = address.parent(); above.isPresent(); above = above.get().parent()) {
        Placed placed = places.get(above.get());
        if (placed != null && !(placed instanceof Placed.Folder)) {
          found = above;
        }
      }
      return found;
    }

    /**
     * Makes the directories missing above a place, highest first.
     *
     * @param address the place
     */
    private void folders(Address address) {
      List<Address> missing = new ArrayList<>();
      for (Optional<Address> above = address.parent(); above.isPresent() && !above.get().isRoot();
          above = above.get().parent()) {
        missing.addFirst(above.get());
      }
      missing.forEach(each -> places.putIfAbsent(each, new Placed.Folder()));
    }

    /**
     * Returns the lock a place's leases hold.
     *
     * @param address the place
     * @return the lock
     */
    private synchronized StampedLock lock(Address address) {
      return locks.computeIfAbsent(address, place -> new StampedLock());
    }

    @Override
    public String toString() {
      return "a tree held in memory";
    }

    /**
     * What a place beneath a tree's root holds.
     */
    private sealed interface Placed {

      /**
       * Names what it is, as a message says it.
       *
       * @return such as {@code "a file"}
       */
      default String kind() {
        return switch (this) {
          case Folder _ -> "a directory";
          case Bytes _ -> "a file";
          case Other _ -> "something other than a file or directory";
        };
      }

      /**
       * A directory.
       */
      record Folder() implements Placed {
      }

      /**
       * A file of bytes.
       *
       * @param content the bytes, never handed out
       */
      record Bytes(byte @NonNull [] content) implements Placed {
      }

      /**
       * Something neither a file nor a directory.
       */
      record Other() implements Placed {
      }
    }

    /**
     * A lease on a file of a tree held in memory, holding its place's lock
     * until it closes.
     */
    @FieldDefaults(level = AccessLevel.PROTECTED, makeFinal = true)
    private abstract static sealed class Leased implements Lease.Read permits Reading, Writing {

      Tree tree;

      Address address;

      StampedLock lock;

      long stamp;

      @NonFinal
      volatile boolean closed;

      /**
       * Holds a lease.
       *
       * @param tree    the tree
       * @param address the leased place
       * @param lock    the place's lock
       * @param stamp   what the lock gave for this lease
       */
      Leased(@NonNull Tree tree, @NonNull Address address, @NonNull StampedLock lock, long stamp) {
        this.tree = tree;
        this.address = address;
        this.lock = lock;
        this.stamp = stamp;
      }

      @Override
      public Address address() {
        return address;
      }

      @Override
      public long size() throws Refusal {
        open();
        return tree.readable(address).length;
      }

      @Override
      public int read(long position, @NonNull ByteBuffer target) throws Refusal {
        open();
        return Lease.Read.copy(tree.readable(address), position, target);
      }

      @Override
      public synchronized void close() {
        if (!closed) {
          closed = true;
          release();
        }
      }

      /**
       * Throws once the lease is closed.
       *
       * @throws IllegalStateException when it is
       */
      protected void open() {
        if (closed) {
          throw new IllegalStateException("A closed lease cannot be used.");
        }
      }

      /**
       * Releases the place's lock.
       */
      protected abstract void release();
    }

    /**
     * A lease reading a file, sharing its place with other read leases.
     */
    private static final class Reading extends Leased {

      /**
       * Holds a read lease.
       *
       * @param tree    the tree
       * @param address the leased place
       * @param lock    the place's lock
       * @param stamp   what the lock gave for reading
       */
      Reading(@NonNull Tree tree, @NonNull Address address, @NonNull StampedLock lock, long stamp) {
        super(tree, address, lock, stamp);
      }

      @Override
      protected void release() {
        lock.unlockRead(stamp);
      }
    }

    /**
     * A lease writing a file, holding its place alone. Its writes land at once,
     * so it reads what it wrote.
     */
    private static final class Writing extends Leased implements Lease.Write {

      /**
       * Holds a write lease.
       *
       * @param tree    the tree
       * @param address the leased place
       * @param lock    the place's lock
       * @param stamp   what the lock gave for writing
       */
      Writing(@NonNull Tree tree, @NonNull Address address, @NonNull StampedLock lock, long stamp) {
        super(tree, address, lock, stamp);
      }

      @Override
      public Optional<Describe> replace(@NonNull Shape.File source) throws IOException {
        open();
        tree.clear(address);
        Describe expected = source.describe();
        byte[] bytes = source.bytes();
        Describe found = Describe.of(expected.name(), bytes, source);
        if (!found.agrees(expected)) {
          throw new Refusal(new Reason.Content.Mismatch(source, expected, found));
        }
        return tree.store(address, bytes);
      }

      @Override
      public Describe delete() throws Refusal {
        open();
        return tree.delete(address);
      }

      @Override
      protected void release() {
        lock.unlockWrite(stamp);
      }
    }
  }
}
