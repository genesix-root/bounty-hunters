package app.genesix.blocks.bountyhunter;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Built-in SQLite coin economy provider (fallback when Vault is absent).
 */
public class SqliteEconomyProvider implements EconomyProvider {

    private final BountyDatabase db;

    public SqliteEconomyProvider(BountyDatabase db) {
        this.db = db;
    }

    @Override
    public boolean isVault() { return false; }

    @Override
    public void getBalance(UUID uuid, Consumer<Long> callback) {
        db.getBalanceAsync(uuid, callback);
    }

    @Override
    public void withdraw(UUID uuid, String playerName, long amount, Consumer<Boolean> callback) {
        db.transactionAsync(conn -> {
            long result = db.withdrawBalance(conn, uuid, playerName, amount);
            return result >= 0L;
        }, callback);
    }

    @Override
    public void deposit(UUID uuid, String playerName, long amount, Runnable callback) {
        db.transactionAsync(conn -> {
            db.depositBalance(conn, uuid, playerName, amount);
            return null;
        }, ignored -> callback.run());
    }
}
