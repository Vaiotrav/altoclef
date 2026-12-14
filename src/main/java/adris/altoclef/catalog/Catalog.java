package adris.altoclef.catalog;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.autopilot.Autopilot;
import adris.altoclef.autopilot.McItems;
import adris.altoclef.autopilot.bridge.DepotAccess;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.core.state.JsonStore;
import adris.altoclef.catalog.core.CatalogEntry;
import adris.altoclef.catalog.core.CatalogQuery;
import adris.altoclef.catalog.core.FileDetails;
import adris.altoclef.catalog.core.GitHubListing;
import adris.altoclef.catalog.core.GitHubSource;
import adris.altoclef.catalog.core.IndexParser;
import adris.altoclef.catalog.core.Licenses;
import adris.altoclef.catalog.core.Locations;
import adris.altoclef.catalog.core.MaterialsCheck;
import adris.altoclef.catalog.core.Merge;
import adris.altoclef.catalog.core.Names;
import adris.altoclef.catalog.core.SourcesConfig;
import adris.altoclef.catalog.core.VersionCheck;
import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.ClientTickEvent;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * The catalog: one list of farms and builds from several sources, in this order (an earlier source wins when two list
 * the same file):
 * <ol>
 *    <li>the built-in library (a copy inside the jar; its online index is checked for updates),</li>
 *    <li>the lists in {@code altoclef/catalog-sources.json} (index.json files online or on this computer),</li>
 *    <li>community GitHub repositories, used only while GitHub shows an open license for them.</li>
 * </ol>
 * Loading and downloads run on two background threads; everything the screens read is replaced in one piece, so it is
 * safe to read from the game thread at any time. Files are downloaded from where they are published, when the player
 * asks for them, into {@code schematics/altoclef-catalog/}.
 */
public final class Catalog {
   public static final String LIBRARY_ID = "library";
   public static final String LIBRARY_NAME = "Built-in library";
   public static final String LIBRARY_ONLINE = "https://raw.githubusercontent.com/Vaiotrav/altoclef/library/library/index.json";
   public static final String LIBRARY_PAGE = "https://github.com/Vaiotrav/altoclef/tree/library/library";
   public static final String LIBRARY_BUNDLED = "resource:/catalog/library/index.json";
   static final String EXAMPLE_RESOURCE = "/catalog/example-index.json";
   static final String EXAMPLE_FILE = "altoclef/catalog-example/index.json";
   static final int MAX_INDEX = 4 << 20;
   static final int MAX_REPO = 1 << 20;
   static final int MAX_TREE = 16 << 20;
   static final int MAX_FILE = 16 << 20;
   static final int MAX_IMAGE = 4 << 20;
   private static final long HOUR = 3600_000L;
   private static final long LIBRARY_MAX_AGE = 6 * HOUR;
   private static final long LIST_MAX_AGE = HOUR;
   private static final long GITHUB_MAX_AGE = 12 * HOUR;
   private static final long FILE_MAX_AGE = 24 * HOUR;
   private static final long IMAGE_MAX_AGE = 7 * 24 * HOUR;
   private static final long AUTO_REFRESH_MS = 10 * 60_000L;
   private static final Catalog INSTANCE = new Catalog();

   public enum FileStage {
      NONE,
      DOWNLOADING,
      READING,
      READY,
      FAILED
   }

   public record FileState(FileStage stage, String message) {
      static final FileState NONE = new FileState(FileStage.NONE, "");
   }

   /** A downloaded, readable schematic. */
   public record Fetched(CatalogEntry entry, File file, FileDetails details) {
   }

   /** A problem worth showing to the player as it is. */
   public static final class CatalogException extends RuntimeException {
      public CatalogException(String message) {
         super(message);
      }
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static final class DetailsFile {
      public int format = 1;
      /** File location -> what it holds. */
      public Map<String, FileDetails> files = new LinkedHashMap<>();
   }

   private record Loaded(List<CatalogEntry> entries, SourceStatus status) {
   }

   private final File dir = new File("altoclef");
   private final JsonStore<SourcesConfig> sourcesStore = new JsonStore<>(new File(this.dir, "catalog-sources.json"), SourcesConfig.class, SourcesConfig::defaults);
   private final JsonStore<DetailsFile> detailsStore = new JsonStore<>(new File(this.dir, "catalog-cache/details.json"), DetailsFile.class, DetailsFile::new);
   private final CatalogHttp http = new CatalogHttp(new File(this.dir, "catalog-cache/http"));
   private final ExecutorService loader = Executors.newSingleThreadExecutor(r -> daemon(r, "AltoClef catalog"));
   private final ExecutorService downloader = Executors.newSingleThreadExecutor(r -> daemon(r, "AltoClef catalog files"));
   private final Object queueLock = new Object();
   private final Object detailsLock = new Object();
   private final AtomicInteger version = new AtomicInteger();
   private final Map<String, FileState> fileStates = new ConcurrentHashMap<>();
   private final Map<String, CompletableFuture<Fetched>> fetching = new ConcurrentHashMap<>();
   /** Source id -> its latest entries (kept while a refresh runs, so nothing disappears meanwhile). */
   private final Map<String, List<CatalogEntry>> bySource = new ConcurrentHashMap<>();
   private final Map<String, SourceStatus> statusById = new ConcurrentHashMap<>();
   private volatile List<String> order = List.of();
   private volatile List<CatalogEntry> entries = List.of();
   private volatile SourcesConfig config = SourcesConfig.defaults();
   private volatile boolean refreshing;
   private volatile long lastOnlineCheck;
   private volatile String configProblem;
   private DetailsFile details = new DetailsFile();
   private CatalogHttp.Mode queued;
   private IndexParser.Result bundledLibrary;
   private boolean initialized;
   private String gameVersion;

   private Catalog() {
   }

   public static Catalog get() {
      return INSTANCE;
   }

   private static Thread daemon(Runnable r, String name) {
      Thread t = new Thread(r, name);
      t.setDaemon(true);
      t.setPriority(Thread.MIN_PRIORITY);
      return t;
   }

   // ================================================================ start and refresh

   /** Load what needs no internet (built-in library, lists on this computer, saved copies). Called once at game start. */
   public synchronized void init() {
      if (this.initialized) {
         return;
      }

      this.initialized = true;
      synchronized (this.detailsLock) {
         this.details = this.detailsStore.load();
      }

      EventBus.subscribe(ClientTickEvent.class, evt -> {
         try {
            GetIt.get().tick();
         } catch (RuntimeException e) {
            Debug.logInternal("Catalog tick: " + e);
         }
      });
      this.schedule(CatalogHttp.Mode.CACHE_ONLY);
   }

   /** Look online when the catalog is opened, at most every 10 minutes (and only when online checks are on). */
   public void ensureFresh() {
      if (!this.refreshing && System.currentTimeMillis() - this.lastOnlineCheck > AUTO_REFRESH_MS) {
         this.schedule(CatalogHttp.Mode.NORMAL);
      }
   }

   /** The Refresh button: ask every source again now (sites that asked us to wait are still respected). */
   public void refresh() {
      this.schedule(CatalogHttp.Mode.FORCE);
   }

   private static int strength(CatalogHttp.Mode m) {
      return switch (m) {
         case CACHE_ONLY -> 0;
         case NORMAL -> 1;
         case FORCE -> 2;
      };
   }

   private void schedule(CatalogHttp.Mode mode) {
      synchronized (this.queueLock) {
         if (this.queued != null) {
            if (strength(mode) > strength(this.queued)) {
               this.queued = mode;
            }

            return;
         }

         this.queued = mode;
      }

      this.refreshing = true;
      this.version.incrementAndGet();
      this.loader.execute(() -> {
         CatalogHttp.Mode m;
         synchronized (this.queueLock) {
            m = this.queued;
            this.queued = null;
         }

         try {
            this.doRefresh(m == null ? CatalogHttp.Mode.CACHE_ONLY : m);
         } catch (Throwable t) {
            Debug.logInternal("Catalog refresh failed: " + t);
         } finally {
            synchronized (this.queueLock) {
               this.refreshing = this.queued != null;
            }

            this.version.incrementAndGet();
         }
      });
   }

   private static boolean onlineAllowed() {
      try {
         return Autopilot.get().settings() == null || Autopilot.get().settings().checkCatalogUpdates;
      } catch (RuntimeException e) {
         return true;
      }
   }

   private void doRefresh(CatalogHttp.Mode requested) {
      CatalogHttp.Mode mode = onlineAllowed() ? requested : CatalogHttp.Mode.CACHE_ONLY;
      SourcesConfig cfg = this.loadConfig();
      this.config = cfg;
      List<String> ids = new ArrayList<>();
      ids.add(LIBRARY_ID);
      cfg.lists.forEach(l -> ids.add(l.id()));
      cfg.github.forEach(g -> ids.add(g.id()));
      this.order = List.copyOf(ids);
      this.bySource.keySet().retainAll(ids);
      this.statusById.keySet().retainAll(ids);
      if (mode != CatalogHttp.Mode.CACHE_ONLY) {
         this.statusById.replaceAll((id, s) -> s.loading());
         this.version.incrementAndGet();
      }

      this.put(LIBRARY_ID, cfg.library ? this.loadLibrary(mode)
         : new Loaded(List.of(), new SourceStatus(LIBRARY_ID, LIBRARY_NAME, SourceStatus.Kind.LIBRARY, SourceStatus.State.OFF,
            "Switched off in catalog-sources.json.", 0, LIBRARY_PAGE)));
      for (SourcesConfig.ListSource l : cfg.lists) {
         this.put(l.id(), l.enabled ? this.loadList(l, mode)
            : new Loaded(List.of(), new SourceStatus(l.id(), listName(l), SourceStatus.Kind.LIST, SourceStatus.State.OFF, "Switched off.", 0, l.url)));
      }

      for (GitHubSource g : cfg.github) {
         this.put(g.id(), g.enabled ? this.loadGitHub(g, mode)
            : new Loaded(List.of(), new SourceStatus(g.id(), g.repo, SourceStatus.Kind.GITHUB, SourceStatus.State.OFF, "Switched off.", 0,
               "https://github.com/" + g.repo)));
      }

      if (mode != CatalogHttp.Mode.CACHE_ONLY) {
         this.lastOnlineCheck = System.currentTimeMillis();
      }
   }

   private void put(String id, Loaded loaded) {
      for (CatalogEntry e : loaded.entries()) {
         e.sourceId = id;
         e.sourceName = loaded.status().name();
      }

      this.bySource.put(id, loaded.entries());
      this.statusById.put(id, loaded.status());
      this.publish();
   }

   /** Merge every source's entries (in source order) and fill in what downloaded files told us. */
   private void publish() {
      List<List<CatalogEntry>> parts = new ArrayList<>();
      for (String id : this.order) {
         parts.add(this.bySource.getOrDefault(id, List.of()));
      }

      List<CatalogEntry> merged = Merge.merge(parts);
      synchronized (this.detailsLock) {
         for (CatalogEntry e : merged) {
            FileDetails d = this.details.files.get(e.primaryFile());
            if (d != null && d.ok() && d.current() && new File(d.file).isFile()) {
               e.applyDetails(d);
            }
         }
      }

      this.entries = List.copyOf(merged);
      this.version.incrementAndGet();
   }

   private SourcesConfig loadConfig() {
      boolean existed = this.sourcesStore.file().isFile();
      SourcesConfig cfg = this.sourcesStore.load();
      this.configProblem = this.sourcesStore.lastError();
      boolean changed = !existed || cfg.addMissingCommunity();
      if (changed && this.configProblem == null) {
         this.sourcesStore.save(cfg);
      }

      // The example list is written next to the sources file the first time (and again if it was deleted but is still listed).
      boolean listsExample = cfg.lists.stream().anyMatch(l -> EXAMPLE_FILE.equals(l.url));
      File example = new File(EXAMPLE_FILE);
      if (listsExample && !example.isFile()) {
         try (InputStream in = Catalog.class.getResourceAsStream(EXAMPLE_RESOURCE)) {
            if (in != null) {
               CatalogHttp.writeAtomic(example, in.readAllBytes());
            }
         } catch (IOException | RuntimeException e) {
            Debug.logInternal("Catalog: could not write the example list: " + e.getMessage());
         }
      }

      return cfg;
   }

   private static String listName(SourcesConfig.ListSource l) {
      return l.name == null || l.name.isBlank() ? Locations.fileName(l.url) : l.name;
   }

   // ================================================================ sources

   private IndexParser.Result bundledLibrary() {
      if (this.bundledLibrary == null) {
         String text = readResourceText(URI.create(LIBRARY_BUNDLED).getPath());
         this.bundledLibrary = text == null ? new IndexParser.Result(List.of(), List.of(), "not bundled")
            : IndexParser.parse(text, LIBRARY_BUNDLED);
      }

      return this.bundledLibrary;
   }

   private Loaded loadLibrary(CatalogHttp.Mode mode) {
      IndexParser.Result bundled = this.bundledLibrary();
      CatalogHttp.Result online = this.http.get(LIBRARY_ONLINE, MAX_INDEX, LIBRARY_MAX_AGE, mode);
      IndexParser.Result fromWeb = online.ok() ? IndexParser.parse(online.text(), LIBRARY_ONLINE) : null;
      boolean useWeb = fromWeb != null && fromWeb.ok() && !fromWeb.entries().isEmpty();
      if (useWeb) {
         logWarnings(LIBRARY_NAME, fromWeb);
         String when = online.live() ? "checked online just now" : "online copy from " + CatalogHttp.clock(online.savedAt());
         return new Loaded(fromWeb.entries(), status(LIBRARY_ID, LIBRARY_NAME, SourceStatus.Kind.LIBRARY, fromWeb.entries().size(),
            when, online, LIBRARY_PAGE));
      }

      if (bundled.ok() && !bundled.entries().isEmpty()) {
         String note = mode == CatalogHttp.Mode.CACHE_ONLY || online.error() == null ? "built in" : "built in (online check: " + online.error() + ")";
         return new Loaded(bundled.entries(), new SourceStatus(LIBRARY_ID, LIBRARY_NAME, SourceStatus.Kind.LIBRARY, SourceStatus.State.OK,
            count(bundled.entries().size()) + ", " + note, bundled.entries().size(), LIBRARY_PAGE));
      }

      String why = fromWeb != null && !fromWeb.ok() ? "the online index is broken (" + fromWeb.error() + ")"
         : mode == CatalogHttp.Mode.CACHE_ONLY ? "not checked online yet" : online.error();
      return new Loaded(List.of(), new SourceStatus(LIBRARY_ID, LIBRARY_NAME, SourceStatus.Kind.LIBRARY, SourceStatus.State.ERROR,
         "Not in this AltoClef build yet; " + why, 0, LIBRARY_PAGE));
   }

   private Loaded loadList(SourcesConfig.ListSource l, CatalogHttp.Mode mode) {
      String name = listName(l);
      String url = l.url == null ? "" : l.url.strip();
      if (url.isEmpty()) {
         return error(l.id(), name, SourceStatus.Kind.LIST, "No url given.", url);
      }

      if (url.toLowerCase(Locale.ROOT).startsWith("http:")) {
         return error(l.id(), name, SourceStatus.Kind.LIST, "Use an https link (plain http is not used).", url);
      }

      if (Locations.isRemote(url)) {
         CatalogHttp.Result r = this.http.get(url, MAX_INDEX, LIST_MAX_AGE, mode);
         if (!r.ok()) {
            return error(l.id(), name, SourceStatus.Kind.LIST, mode == CatalogHttp.Mode.CACHE_ONLY ? "Not loaded yet." : r.error(), url);
         }

         IndexParser.Result parsed = IndexParser.parse(r.text(), url);
         if (!parsed.ok()) {
            return error(l.id(), name, SourceStatus.Kind.LIST, "Not a catalog list: " + parsed.error(), url);
         }

         logWarnings(name, parsed);
         return new Loaded(parsed.entries(), status(l.id(), name, SourceStatus.Kind.LIST, parsed.entries().size(), skipped(parsed), r, url));
      }

      File f;
      try {
         f = url.startsWith("file:") ? new File(URI.create(url)) : new File(url);
      } catch (RuntimeException e) {
         return error(l.id(), name, SourceStatus.Kind.LIST, "Not a file path: " + url, url);
      }

      byte[] data = CatalogHttp.readFile(f, MAX_INDEX);
      if (data == null) {
         return error(l.id(), name, SourceStatus.Kind.LIST, f.isFile() ? "File too big (over 4 MB)." : "File not found: " + f.getPath(), url);
      }

      IndexParser.Result parsed = IndexParser.parse(new String(data, StandardCharsets.UTF_8), f.getAbsoluteFile().toURI().toString());
      if (!parsed.ok()) {
         return error(l.id(), name, SourceStatus.Kind.LIST, "Not a catalog list: " + parsed.error(), url);
      }

      logWarnings(name, parsed);
      String note = skipped(parsed);
      return new Loaded(parsed.entries(), new SourceStatus(l.id(), name, SourceStatus.Kind.LIST, SourceStatus.State.OK,
         count(parsed.entries().size()) + (note.isEmpty() ? "" : ", " + note), parsed.entries().size(), url));
   }

   private Loaded loadGitHub(GitHubSource g, CatalogHttp.Mode mode) {
      String link = "https://github.com/" + g.repo;
      if (!g.valid()) {
         return error(g.id(), String.valueOf(g.repo), SourceStatus.Kind.GITHUB, "Write the repository as owner/name.", link);
      }

      CatalogHttp.Result repo = this.http.get(GitHubListing.repoUrl(g), MAX_REPO, GITHUB_MAX_AGE, mode);
      if (!repo.ok()) {
         return error(g.id(), g.repo, SourceStatus.Kind.GITHUB, mode == CatalogHttp.Mode.CACHE_ONLY ? "Not loaded yet." : repo.error(), link);
      }

      String branch = GitHubListing.branch(g, repo.text());
      CatalogHttp.Result tree = this.http.get(GitHubListing.treeUrl(g, branch), MAX_TREE, GITHUB_MAX_AGE, mode);
      if (!tree.ok()) {
         return error(g.id(), g.repo, SourceStatus.Kind.GITHUB, mode == CatalogHttp.Mode.CACHE_ONLY ? "Not loaded yet." : tree.error(), link);
      }

      GitHubListing.Result r = GitHubListing.entries(g, repo.text(), tree.text());
      if (r.refused() != null) {
         return new Loaded(List.of(), new SourceStatus(g.id(), g.repo, SourceStatus.Kind.GITHUB, SourceStatus.State.NOT_USED,
            "Not used: " + r.refused() + ".", 0, link));
      }

      String note = Licenses.describe(r.license()) + (r.truncated() ? ", GitHub listed only part of it" : "");
      CatalogHttp.Result older = repo.live() || repo.error() == null ? tree : repo;
      return new Loaded(r.entries(), status(g.id(), g.repo, SourceStatus.Kind.GITHUB, r.entries().size(), note, older, link));
   }

   private static Loaded error(String id, String name, SourceStatus.Kind kind, String why, String link) {
      return new Loaded(List.of(), new SourceStatus(id, name, kind, SourceStatus.State.ERROR, why == null ? "Could not load it." : why, 0, link));
   }

   /** OK, or SAVED_COPY when the site could not be asked and a saved copy is shown. */
   private static SourceStatus status(String id, String name, SourceStatus.Kind kind, int n, String note, CatalogHttp.Result r, String link) {
      String text = count(n) + (note == null || note.isEmpty() ? "" : ", " + note);
      if (r.error() != null && !r.live()) {
         return new SourceStatus(id, name, kind, SourceStatus.State.SAVED_COPY,
            text + " (saved copy from " + CatalogHttp.clock(r.savedAt()) + "; " + r.error() + ")", n, link);
      }

      return new SourceStatus(id, name, kind, SourceStatus.State.OK, text, n, link);
   }

   private static String count(int n) {
      return n == 1 ? "1 entry" : n + " entries";
   }

   private static String skipped(IndexParser.Result r) {
      return r.warnings().isEmpty() ? "" : r.warnings().size() + " skipped (see the log)";
   }

   private static void logWarnings(String source, IndexParser.Result r) {
      for (String w : r.warnings()) {
         Debug.logInternal("Catalog (" + source + "): " + w);
      }
   }

   // ================================================================ reading

   public List<CatalogEntry> entries() {
      return this.entries;
   }

   public List<CatalogEntry> search(CatalogQuery q) {
      return q.apply(this.entries);
   }

   /** By key ("library:iron-farm"), id, or name. */
   public Optional<CatalogEntry> find(String ref) {
      if (ref == null || ref.isBlank()) {
         return Optional.empty();
      }

      String r = ref.strip();
      List<CatalogEntry> all = this.entries;
      for (CatalogEntry e : all) {
         if (e.key().equalsIgnoreCase(r)) {
            return Optional.of(e);
         }
      }

      for (CatalogEntry e : all) {
         if (e.id.equalsIgnoreCase(r)) {
            return Optional.of(e);
         }
      }

      String slug = Names.slug(r);
      for (CatalogEntry e : all) {
         if (Names.slug(e.name).equals(slug)) {
            return Optional.of(e);
         }
      }

      return Optional.empty();
   }

   /** Source statuses in catalog order. */
   public List<SourceStatus> statuses() {
      List<SourceStatus> out = new ArrayList<>();
      for (String id : this.order) {
         SourceStatus s = this.statusById.get(id);
         if (s != null) {
            out.add(s);
         }
      }

      return out;
   }

   /** Goes up whenever entries, statuses or file states change (screens redraw then). */
   public int version() {
      return this.version.get();
   }

   public boolean refreshing() {
      return this.refreshing;
   }

   public boolean onlineChecksOn() {
      return onlineAllowed();
   }

   /** A problem with catalog-sources.json (a copy was kept as .broken), or null. */
   public String configProblem() {
      return this.configProblem;
   }

   public File sourcesFile() {
      return this.sourcesStore.file();
   }

   public String gameVersion() {
      if (this.gameVersion == null) {
         try {
            this.gameVersion = SharedConstants.getCurrentVersion().name();
         } catch (RuntimeException e) {
            this.gameVersion = "";
         }
      }

      return this.gameVersion;
   }

   /** "" when the entry fits this game version. */
   public String versionWarning(CatalogEntry e) {
      return VersionCheck.warning(e.minecraft, this.gameVersion(), e.isFarm());
   }

   public FileState fileState(CatalogEntry e) {
      return this.fileStates.getOrDefault(e.key(), FileState.NONE);
   }

   /** Materials against the inventory and the depot. Game thread. */
   public MaterialsCheck.Summary materials(CatalogEntry e) {
      Map<String, Integer> inventory = Map.of();
      Map<String, Integer> depot = Map.of();
      if (AltoClef.inGame()) {
         LocalPlayer p = Minecraft.getInstance().player;
         inventory = p == null ? Map.of() : McItems.inventory(p);
         DepotAccess d = Autopilot.get().depot();
         depot = d.exists() ? d.counts() : Map.of();
      }

      Set<String> cantGet = new HashSet<>();
      for (String item : e.materials.keySet()) {
         String bare = ItemNames.bare(item);
         if (!TaskCatalogue.taskExists(bare)) {
            cantGet.add(bare);
         }
      }

      return MaterialsCheck.compare(e.materials, inventory, depot, cantGet);
   }

   // ================================================================ files

   /** Download (or copy) the entry's schematic and read it. One download per entry at a time. */
   public CompletableFuture<Fetched> fetch(CatalogEntry e) {
      String key = e.key();
      synchronized (this.fetching) {
         CompletableFuture<Fetched> running = this.fetching.get(key);
         if (running != null) {
            return running;
         }

         CompletableFuture<Fetched> f = CompletableFuture.supplyAsync(() -> this.doFetch(e), this.downloader);
         this.fetching.put(key, f);
         // Runs at once (on this thread, under the same lock) when the download already finished.
         f.whenComplete((ok, err) -> {
            synchronized (this.fetching) {
               this.fetching.remove(key, f);
            }
         });
         return f;
      }
   }

   private Fetched doFetch(CatalogEntry e) {
      try {
         String location = e.primaryFile();
         if (location == null) {
            throw new CatalogException("This entry has no schematic file to build.");
         }

         this.state(e, FileStage.DOWNLOADING, "Downloading " + Locations.fileName(location) + "...");
         byte[] data = this.readLocation(e, location);
         String sha = CatalogHttp.sha256(data);
         File dest = this.destination(e);
         FileDetails d;
         synchronized (this.detailsLock) {
            d = this.details.files.get(location);
         }

         boolean sameFile = dest.isFile() && dest.length() == data.length && d != null && sha.equals(d.sha256);
         if (!sameFile) {
            CatalogHttp.writeAtomic(dest, data);
         }

         if (d == null || !d.current() || !sha.equals(d.sha256) || !dest.getPath().equals(d.file) || d.error != null && !sameFile) {
            this.state(e, FileStage.READING, "Reading the schematic...");
            d = analyze(location, dest, sha, data.length);
            synchronized (this.detailsLock) {
               this.details.files.put(location, d);
               this.detailsStore.save(this.details);
            }
         }

         e.applyDetails(d);
         for (CatalogEntry same : this.entries) {
            if (location.equals(same.primaryFile())) {
               same.applyDetails(d);
            }
         }

         if (!d.ok()) {
            throw new CatalogException(d.error);
         }

         this.state(e, FileStage.READY, "Downloaded: " + dest.getName());
         return new Fetched(e, dest, d);
      } catch (CatalogException ex) {
         this.state(e, FileStage.FAILED, ex.getMessage());
         throw ex;
      } catch (IOException | RuntimeException ex) {
         String why = "Could not save the file (" + ex.getClass().getSimpleName() + (ex.getMessage() == null ? "" : ": " + ex.getMessage()) + ").";
         this.state(e, FileStage.FAILED, why);
         throw new CatalogException(why);
      }
   }

   private void state(CatalogEntry e, FileStage stage, String message) {
      this.fileStates.put(e.key(), new FileState(stage, message));
      this.version.incrementAndGet();
   }

   /** schematics/altoclef-catalog/(source)/(entry id).(litematic|schem|schematic), next to Baritone's and Litematica's own. */
   private File destination(CatalogEntry e) {
      File base = new File(Minecraft.getInstance().gameDirectory, "schematics/altoclef-catalog");
      return new File(new File(base, Names.safeFileName(e.sourceId)), Names.safeFileName(e.id) + "." + e.primaryKind());
   }

   private byte[] readLocation(CatalogEntry e, String location) {
      if (Locations.isRemote(location)) {
         CatalogHttp.Result r = this.http.get(location, MAX_FILE, FILE_MAX_AGE, CatalogHttp.Mode.NORMAL);
         if (r.ok()) {
            return r.body();
         }

         // The built-in library: the copy inside the jar, when the online one can't be downloaded.
         if (LIBRARY_ID.equals(e.sourceId)) {
            for (CatalogEntry b : this.bundledLibrary().entries()) {
               if (b.id.equals(e.id) && b.primaryFile() != null) {
                  byte[] data = readResource(URI.create(b.primaryFile()).getPath(), MAX_FILE);
                  if (data != null) {
                     return data;
                  }
               }
            }
         }

         throw new CatalogException("Download failed: " + r.error());
      }

      if (Locations.isResource(location)) {
         byte[] data = readResource(URI.create(location).getPath(), MAX_FILE);
         if (data == null) {
            throw new CatalogException("The file is missing from this AltoClef build.");
         }

         return data;
      }

      if (Locations.isFile(location)) {
         File f = new File(URI.create(location));
         byte[] data = CatalogHttp.readFile(f, MAX_FILE);
         if (data == null) {
            throw new CatalogException(f.isFile() ? "The file is bigger than 16 MB." : "File not found: " + f.getPath());
         }

         return data;
      }

      throw new CatalogException("Unknown file location.");
   }

   private static FileDetails analyze(String location, File dest, String sha, long bytes) {
      FileDetails d = new FileDetails();
      d.location = location;
      d.sha256 = sha;
      d.bytes = bytes;
      d.file = dest.getPath();
      d.readAt = System.currentTimeMillis();
      d.reader = FileDetails.CURRENT_READER;
      try {
         // AltoClef's own reader (the one @schem and the project builder use), so the numbers match the build.
         adris.altoclef.design.BlockGrid grid = adris.altoclef.project.SchematicFiles.read(dest).trimmed();
         adris.altoclef.design.Bom bom = adris.altoclef.design.Bom.of(grid, Map.of(), adris.altoclef.project.McStates::itemExists);
         d.size = new int[]{grid.width(), grid.height(), grid.length()};
         d.materials = new LinkedHashMap<>();
         for (Map.Entry<String, Integer> m : adris.altoclef.project.ProjectMaterials.needsOf(bom).entrySet()) {
            if (m.getValue() != null && m.getValue() > 0) {
               d.materials.merge(ItemNames.bare(m.getKey()), m.getValue(), Integer::sum);
            }
         }

         d.blocks = grid.solidCount();
         if (d.blocks == 0) {
            d.error = "The schematic is empty.";
         }
      } catch (Throwable t) {
         d.error = "AltoClef can't read this file (" + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()) + ").";
      }

      return d;
   }

   /** The entry whose downloaded copy is this file (Get it picks up a placement made before a disconnect), or null. */
   public CatalogEntry entryForFile(File file) {
      File want = file.getAbsoluteFile().toPath().normalize().toFile();
      for (CatalogEntry e : this.entries) {
         if (e.primaryFile() != null && this.destination(e).getAbsoluteFile().toPath().normalize().toFile().equals(want)) {
            return e;
         }
      }

      return null;
   }

   /** Bytes of a preview image or other small file (saved copies are used for a week). */
   public CompletableFuture<byte[]> bytes(String location) {
      return CompletableFuture.supplyAsync(() -> {
         if (Locations.isRemote(location)) {
            CatalogHttp.Result r = this.http.get(location, MAX_IMAGE, IMAGE_MAX_AGE, CatalogHttp.Mode.NORMAL);
            if (!r.ok()) {
               throw new CatalogException(r.error());
            }

            return r.body();
         }

         byte[] data = Locations.isResource(location) ? readResource(URI.create(location).getPath(), MAX_IMAGE)
            : Locations.isFile(location) ? CatalogHttp.readFile(new File(URI.create(location)), MAX_IMAGE) : null;
         if (data == null) {
            throw new CatalogException("Image not found.");
         }

         return data;
      }, this.downloader);
   }

   private static String readResourceText(String path) {
      byte[] data = readResource(path, MAX_INDEX);
      return data == null ? null : new String(data, StandardCharsets.UTF_8);
   }

   private static byte[] readResource(String path, int max) {
      if (path == null || !path.startsWith("/catalog/")) {
         return null;
      }

      try (InputStream in = Catalog.class.getResourceAsStream(path)) {
         return in == null ? null : CatalogHttp.readCapped(in, max);
      } catch (IOException | RuntimeException e) {
         return null;
      }
   }

   /** The message of a failed future, as it can be shown to the player. */
   public static String reason(Throwable t) {
      Throwable c = t;
      while ((c instanceof CompletionException || c instanceof java.util.concurrent.ExecutionException) && c.getCause() != null) {
         c = c.getCause();
      }

      if (c instanceof CatalogException) {
         return c.getMessage();
      }

      return "Something went wrong (" + c.getClass().getSimpleName() + (c.getMessage() == null ? "" : ": " + c.getMessage()) + ").";
   }
}
