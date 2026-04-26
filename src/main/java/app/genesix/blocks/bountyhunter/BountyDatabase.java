package app.genesix.blocks.bountyhunter;

import app.genesix.blocks.blueprints.data.BaseDatabaseManager;
import org.bukkit.plugin.Plugin;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

public class BountyDatabase extends BaseDatabaseManager {

    public BountyDatabase(Plugin plugin) {
        super(plugin, "bountyhunter.db");
    }

    @Override
    protected List<String> getTableDefinitions() {
        return List.of(
            """
            CREATE TABLE IF NOT EXISTS bounties (
              target_uuid TEXT NOT NULL PRIMARY KEY,
              target_name TEXT NOT NULL,
              total_amount INTEGER NOT NULL DEFAULT 0,
              bounty_count INTEGER NOT NULL DEFAULT 0
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS hunter_stats (
              hunter_uuid TEXT NOT NULL PRIMARY KEY,
              hunter_name TEXT NOT NULL,
              total_collected INTEGER NOT NULL DEFAULT 0,
              bounties_claimed INTEGER NOT NULL DEFAULT 0
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS coin_balances (
              player_uuid TEXT NOT NULL PRIMARY KEY,
              balance INTEGER NOT NULL DEFAULT 0
            )
            """
        );
    }

    // ── Bounty queries ──────────────────────────────────────────────────────

    public void loadAllBountiesAsync(Consumer<List<BountyEntry>> callback) {
        readOnlyAsync(conn -> {
            List<BountyEntry> list = new ArrayList<>();
            try (var ps = conn.prepareStatement(
                    "SELECT target_uuid, target_name, total_amount, bounty_count FROM bounties ORDER BY total_amount DESC")) {
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    list.add(new BountyEntry(
                        UUID.fromString(rs.getString("target_uuid")),
                        rs.getString("target_name"),
                        rs.getLong("total_amount"),
                        rs.getInt("bounty_count")
                    ));
                }
            }
            return list;
        }, callback);
    }

    public void getBountyAsync(UUID targetUuid, Consumer<BountyEntry> callback) {
        readOnlyAsync(conn -> getBounty(conn, targetUuid), callback);
    }

    public BountyEntry getBounty(Connection conn, UUID targetUuid) throws SQLException {
        try (var ps = conn.prepareStatement(
                "SELECT target_uuid, target_name, total_amount, bounty_count FROM bounties WHERE target_uuid = ?")) {
            ps.setString(1, targetUuid.toString());
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return new BountyEntry(
                    UUID.fromString(rs.getString("target_uuid")),
                    rs.getString("target_name"),
                    rs.getLong("total_amount"),
                    rs.getInt("bounty_count")
                );
            }
            return null;
        }
    }

    /** Upserts (merges) a bounty: adds amount to target's total and increments count. */
    public void mergeBounty(Connection conn, UUID targetUuid, String targetName, long amount) throws SQLException {
        try (var ps = conn.prepareStatement(
                "INSERT INTO bounties (target_uuid, target_name, total_amount, bounty_count) VALUES (?, ?, ?, 1) " +
                "ON CONFLICT(target_uuid) DO UPDATE SET total_amount = total_amount + excluded.total_amount, " +
                "bounty_count = bounty_count + 1, target_name = excluded.target_name")) {
            ps.setString(1, targetUuid.toString());
            ps.setString(2, targetName);
            ps.setLong(3, amount);
            ps.executeUpdate();
        }
    }

    /** Removes the bounty for a target. Returns the entry that was removed (or null). */
    public BountyEntry removeBounty(Connection conn, UUID targetUuid) throws SQLException {
        BountyEntry entry = getBounty(conn, targetUuid);
        if (entry == null) return null;
        try (var ps = conn.prepareStatement("DELETE FROM bounties WHERE target_uuid = ?")) {
            ps.setString(1, targetUuid.toString());
            ps.executeUpdate();
        }
        return entry;
    }

    // ── Hunter stats ────────────────────────────────────────────────────────

    public void updateHunterStats(Connection conn, UUID hunterUuid, String hunterName, long amount) throws SQLException {
        try (var ps = conn.prepareStatement(
                "INSERT INTO hunter_stats (hunter_uuid, hunter_name, total_collected, bounties_claimed) VALUES (?, ?, ?, 1) " +
                "ON CONFLICT(hunter_uuid) DO UPDATE SET total_collected = total_collected + excluded.total_collected, " +
                "bounties_claimed = bounties_claimed + 1, hunter_name = excluded.hunter_name")) {
            ps.setString(1, hunterUuid.toString());
            ps.setString(2, hunterName);
            ps.setLong(3, amount);
            ps.executeUpdate();
        }
    }

    public record HunterEntry(String hunterName, long totalCollected, int bountiesClaimed) {}

    public void getTopHuntersAsync(int limit, Consumer<List<HunterEntry>> callback) {
        readOnlyAsync(conn -> {
            List<HunterEntry> list = new ArrayList<>();
            try (var ps = conn.prepareStatement(
                    "SELECT hunter_name, total_collected, bounties_claimed FROM hunter_stats ORDER BY total_collected DESC LIMIT ?")) {
                ps.setInt(1, limit);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    list.add(new HunterEntry(
                        rs.getString("hunter_name"),
                        rs.getLong("total_collected"),
                        rs.getInt("bounties_claimed")
                    ));
                }
            }
            return list;
        }, callback);
    }

    // ── Fallback coin balance ───────────────────────────────────────────────

    public long getBalance(Connection conn, UUID uuid) throws SQLException {
        try (var ps = conn.prepareStatement(
                "SELECT balance FROM coin_balances WHERE player_uuid = ?")) {
            ps.setString(1, uuid.toString());
            ResultSet rs = ps.executeQuery();
            return rs.next() ? rs.getLong("balance") : 0L;
        }
    }

    public void getBalanceAsync(UUID uuid, Consumer<Long> callback) {
        readOnlyAsync(conn -> getBalance(conn, uuid), callback);
    }

    /** Withdraw amount from balance. Returns new balance or -1 if insufficient. */
    public long withdrawBalance(Connection conn, UUID uuid, String name, long amount) throws SQLException {
        long current = getBalance(conn, uuid);
        if (current < amount) return -1L;
        long newBalance = current - amount;
        try (var ps = conn.prepareStatement(
                "INSERT INTO coin_balances (player_uuid, balance) VALUES (?, ?) " +
                "ON CONFLICT(player_uuid) DO UPDATE SET balance = excluded.balance")) {
            ps.setString(1, uuid.toString());
            ps.setLong(2, newBalance);
            ps.executeUpdate();
        }
        return newBalance;
    }

    /** Deposit amount to balance. Returns new balance. */
    public long depositBalance(Connection conn, UUID uuid, String name, long amount) throws SQLException {
        long current = getBalance(conn, uuid);
        long newBalance = current + amount;
        try (var ps = conn.prepareStatement(
                "INSERT INTO coin_balances (player_uuid, balance) VALUES (?, ?) " +
                "ON CONFLICT(player_uuid) DO UPDATE SET balance = excluded.balance")) {
            ps.setString(1, uuid.toString());
            ps.setLong(2, newBalance);
            ps.executeUpdate();
        }
        return newBalance;
    }
}
