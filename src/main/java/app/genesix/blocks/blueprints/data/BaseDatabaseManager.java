package app.genesix.blocks.blueprints.data;

import java.io.File;
import java.sql.*;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/**
 * Blueprint for SQLite-backed data persistence with thread-safe async access.
 *
 * <p>Extend this class and implement {@link #getTableDefinitions()}.
 * All runtime DB access goes through two async methods:</p>
 * <ul>
 *   <li>{@link #readOnlyAsync} — SELECT only, no writes</li>
 *   <li>{@link #transactionAsync} — any operation that writes
 *       (INSERT, UPDATE, DELETE), even if it also reads. Atomic.</li>
 * </ul>
 *
 * <h3>Threading model</h3>
 * <p>A <b>single-threaded executor</b> serializes ALL database operations.
 * <b>NEVER</b> use {@code Bukkit.getScheduler().runTaskAsynchronously()}
 * for database operations — it causes {@code SQLITE_BUSY} errors.</p>
 *
 * <p><b>IMPORTANT — build.gradle.kts:</b> Uncomment the Shadow plugin and
 * change sqlite-jdbc to {@code implementation}.</p>
 *
 * <h3>Subclass pattern</h3>
 * <pre>{@code
 * public class MyDatabase extends BaseDatabaseManager {
 *     public MyDatabase(Plugin plugin) { super(plugin, "myplugin.db"); }
 *
 *     @Override
 *     protected List<String> getTableDefinitions() {
 *         return List.of("CREATE TABLE IF NOT EXISTS ...");
 *     }
 * }
 * }</pre>
 *
 * <h3>Lifecycle</h3>
 * <pre>{@code
 * // In setup():
 * db = new MyDatabase(this);
 * db.initialize();
 * // In teardown():
 * db.close();  // drains all pending writes, then closes connection
 * }</pre>
 *
 * @since 1.0.0
 */
public abstract class BaseDatabaseManager {

    private final Plugin plugin;
    private final File dbFile;
    private final Logger logger;
    private Connection connection;

    /** Single thread serializes all DB operations — no concurrent writer conflicts. */
    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "db-thread");
        t.setDaemon(true);
        return t;
    });

    /**
     * @param plugin   the owning plugin instance
     * @param fileName the database file name (e.g. {@code "plugin.db"})
     */
    protected BaseDatabaseManager(Plugin plugin, String fileName) {
        this.plugin = plugin;
        this.dbFile = new File(plugin.getDataFolder(), fileName);
        this.logger = plugin.getLogger();
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /**
     * Opens the SQLite connection and creates tables.
     * Call once in {@code setup()}. Safe to call synchronously.
     *
     * @throws SQLException if the connection or table creation fails
     */
    public void initialize() throws SQLException {
        if (!dbFile.getParentFile().exists()) {
            dbFile.getParentFile().mkdirs();
        }

        connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());

        try (Statement stmt = connection.createStatement()) {
            stmt.execute("PRAGMA journal_mode=WAL");
            stmt.execute("PRAGMA busy_timeout=5000");

            for (String ddl : getTableDefinitions()) {
                stmt.execute(ddl);
            }
        }

        logger.info("Database initialized: " + dbFile.getName());
    }

    /**
     * Drains all pending DB operations and closes the connection.
     *
     * <p>Call from {@code teardown()} — this is the ONLY shutdown method
     * you need. All queued operations complete before the connection
     * closes. Do NOT call any DB methods directly in {@code teardown()}
     * — {@code close()} handles everything.</p>
     *
     * @param beforeClose optional action to run on the DB thread after all
     *                    pending operations complete but before the connection
     *                    closes. Use for final persistence (e.g. saving all
     *                    cached player data). Receives the raw JDBC connection
     *                    — use {@code conn.prepareStatement()} directly.
     *                    Do NOT call {@code readOnlyAsync}/{@code transactionAsync}
     *                    inside this lambda — the executor is about to shut down.
     *                    Pass {@code null} if not needed.
     */
    @SuppressWarnings("FutureReturnValueIgnored")
    public void close(java.util.function.Consumer<Connection> beforeClose) {
        if (beforeClose != null) {
            dbExecutor.submit(() -> {
                try {
                    beforeClose.accept(connection);
                } catch (Exception e) {
                    logger.log(Level.WARNING, "DB pre-close action failed", e);
                }
            });
        }
        dbExecutor.shutdown();
        try {
            if (!dbExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                dbExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            dbExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        if (connection != null) {
            try {
                connection.close();
                logger.info("Database connection closed.");
            } catch (SQLException e) {
                logger.log(Level.SEVERE, "Failed to close database connection", e);
            }
        }
    }

    /**
     * Drains all pending DB operations and closes the connection.
     * Shorthand for {@code close(null)}.
     */
    public void close() {
        close(null);
    }

    // ------------------------------------------------------------------
    // Abstract: agent must implement
    // ------------------------------------------------------------------

    /**
     * Returns the SQL DDL statements to create tables and indexes.
     *
     * <p>Each string should be a complete {@code CREATE TABLE IF NOT EXISTS}
     * or {@code CREATE INDEX IF NOT EXISTS} statement.</p>
     */
    protected abstract List<String> getTableDefinitions();

    // ------------------------------------------------------------------
    // Async helpers — use these for ALL runtime DB access
    // ------------------------------------------------------------------

    /**
     * Functional interface for query lambdas that may throw {@link SQLException}.
     *
     * <p>Declares {@code throws SQLException} so JDBC calls can be used
     * directly without wrapping in {@code try/catch}.</p>
     */
    @FunctionalInterface
    public interface SqlQuery<T> {
        T execute(Connection conn) throws SQLException;
    }

    /**
     * Run a read query on the DB thread, return a result to the main thread.
     *
     * <p>On failure, {@code onResult} receives {@code null}.
     * The callback runs on the main server thread
     * (via {@code Bukkit.getScheduler().runTask()}) — safe to call
     * Bukkit API directly in the callback.</p>
     *
     * <p>The query lambda runs on the DB thread — return raw data only.
     * Resolve to Bukkit objects (players, worlds) in the callback:</p>
     * <pre>{@code
     * // Return raw UUIDs from DB, resolve to Player in callback:
     * readOnlyAsync(conn -> {
     *     List<UUID> uuids = new ArrayList<>();
     *     try (var ps = conn.prepareStatement("SELECT uuid FROM bounties")) {
     *         var rs = ps.executeQuery();
     *         while (rs.next()) uuids.add(UUID.fromString(rs.getString(1)));
     *     }
     *     return uuids;
     * }, uuids -> {
     *     // Main thread — Bukkit API safe here
     *     for (UUID uuid : uuids) {
     *         Player player = Bukkit.getPlayer(uuid);
     *         if (player != null) player.sendMessage(...);
     *     }
     * });
     * }</pre>
     *
     * @param queryFunc runs on DB thread — JDBC only, no Bukkit API
     * @param onResult  runs on main thread with the query result (null on error)
     */
    @SuppressWarnings("FutureReturnValueIgnored")
    public <T> void readOnlyAsync(SqlQuery<T> queryFunc,
                               java.util.function.Consumer<T> onResult) {
        // Delegates to transactionAsync so accidental writes inside a
        // "read-only" call still get transaction protection (autocommit off,
        // rollback on failure) instead of silently corrupting data.
        // The method name signals read-only intent for code clarity;
        // the transaction wrapper is a safety net, not a performance cost.
        transactionAsync(queryFunc::execute, onResult);
    }

    /**
     * Functional interface for transaction lambdas that may throw {@link SQLException}.
     *
     * <p>Declares {@code throws SQLException} so JDBC calls can be used
     * directly without wrapping in {@code try/catch}.</p>
     */
    @FunctionalInterface
    public interface SqlTransaction<T> {
        T execute(Connection conn) throws SQLException;
    }

    /**
     * Execute DB writes (and optional reads) as a single atomic transaction,
     * returning a result to the main thread.
     *
     * <p>This is the ONLY write API. Use for all writes — single or
     * multi-statement. The transaction overhead is negligible for SQLite.</p>
     *
     * <p>The blueprint handles {@code setAutoCommit(false)}, {@code commit()},
     * {@code rollback()}, and restoring {@code setAutoCommit(true)}.</p>
     *
     * <p>Inside the lambda, use {@code conn.prepareStatement()} for ALL
     * reads and writes so {@link SQLException}s propagate and trigger
     * rollback.</p>
     *
     * <p><b>Example — atomic transfer with read + two writes:</b></p>
     * <pre>{@code
     * public void transfer(UUID from, UUID to, int amount, Consumer<TransferResult> callback) {
     *     transactionAsync(conn -> {
     *         // READ inside transaction — no cache needed
     *         long balance;
     *         try (var ps = conn.prepareStatement("SELECT balance FROM coins WHERE uuid = ?")) {
     *             ps.setString(1, from.toString());
     *             var rs = ps.executeQuery();
     *             balance = rs.next() ? rs.getLong(1) : 0;
     *         }
     *         if (balance < amount) return TransferResult.INSUFFICIENT;
     *
     *         // WRITE 1: deduct
     *         try (var ps = conn.prepareStatement("UPDATE coins SET balance = balance - ? WHERE uuid = ?")) {
     *             ps.setInt(1, amount); ps.setString(2, from.toString());
     *             ps.executeUpdate();
     *         }
     *         // WRITE 2: credit (INSERT OR IGNORE ensures receiver row exists)
     *         try (var ps = conn.prepareStatement("INSERT OR IGNORE INTO coins (uuid, balance) VALUES (?, 0)")) {
     *             ps.setString(1, to.toString()); ps.executeUpdate();
     *         }
     *         try (var ps = conn.prepareStatement("UPDATE coins SET balance = balance + ? WHERE uuid = ?")) {
     *             ps.setInt(1, amount); ps.setString(2, to.toString());
     *             ps.executeUpdate();
     *         }
     *
     *         return TransferResult.SUCCESS;
     *     }, callback);
     * }
     * }</pre>
     *
     * @param txFunc   runs on DB thread inside a transaction — JDBC only,
     *                 no Bukkit API. Return raw data (UUIDs, strings, numbers).
     *                 If this throws, the transaction is rolled back and
     *                 {@code onResult} receives {@code null}.
     * @param onResult runs on main thread (via {@code Bukkit.getScheduler().runTask()})
     *                 with the result ({@code null} on error).
     *                 Safe to call Bukkit API directly in this callback.
     */
    @SuppressWarnings("FutureReturnValueIgnored")
    public <T> void transactionAsync(SqlTransaction<T> txFunc,
                                     java.util.function.Consumer<T> onResult) {
        dbExecutor.submit(() -> {
            T result = null;
            try {
                connection.setAutoCommit(false);
                result = txFunc.execute(connection);
                connection.commit();
            } catch (Exception e) {
                try { connection.rollback(); } catch (SQLException re) {
                    logger.log(Level.SEVERE, "Transaction rollback failed", re);
                }
                logger.log(Level.WARNING, "DB transaction failed, rolled back", e);
            } finally {
                try { connection.setAutoCommit(true); } catch (SQLException e) {
                    logger.log(Level.SEVERE, "Failed to restore autoCommit", e);
                }
            }
            final T finalResult = result;
            Bukkit.getScheduler().runTask(plugin, () -> onResult.accept(finalResult));
        });
    }

    // ------------------------------------------------------------------
    // Statement helper — use inside readOnlyAsync and transactionAsync lambdas
    // ------------------------------------------------------------------

    /**
     * Prepares a statement with bound parameters. Caller must close.
     *
     * <p>Use inside {@link #readOnlyAsync} and {@link #transactionAsync}
     * lambdas for convenient parameter binding. Always use try-with-resources.</p>
     *
     * @throws SQLException if preparation or parameter binding fails
     */
    protected PreparedStatement prepare(String sql, Object... params) throws SQLException {
        PreparedStatement stmt = connection.prepareStatement(sql);
        try {
            for (int i = 0; i < params.length; i++) {
                Object p = params[i];
                if (p instanceof String s) {
                    stmt.setString(i + 1, s);
                } else if (p instanceof Long l) {
                    stmt.setLong(i + 1, l);
                } else if (p instanceof Integer n) {
                    stmt.setInt(i + 1, n);
                } else if (p instanceof Double d) {
                    stmt.setDouble(i + 1, d);
                } else if (p instanceof Timestamp ts) {
                    stmt.setTimestamp(i + 1, ts);
                } else {
                    stmt.setObject(i + 1, p);
                }
            }
        } catch (SQLException e) {
            stmt.close();
            throw e;
        }
        return stmt;
    }

    /** Returns the plugin logger. */
    protected Logger log() {
        return logger;
    }

    /** Returns the owning plugin instance. */
    protected Plugin getPlugin() {
        return plugin;
    }
}
