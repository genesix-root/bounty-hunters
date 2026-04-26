package app.genesix.blocks.bountyhunter;

import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Abstraction over Vault economy and the built-in SQLite coin system.
 * Commands and BountyManager use this interface only — never reference
 * VaultEconomyProvider directly in unconditionally-loaded classes.
 */
public interface EconomyProvider {

    /** Returns true if this provider uses Vault (external economy). */
    boolean isVault();

    /**
     * Gets the balance for a player by UUID.
     * Calls the given callback on the main thread with the balance.
     */
    void getBalance(UUID uuid, java.util.function.Consumer<Long> callback);

    /**
     * Withdraws amount from a player. Callback receives true on success, false if insufficient.
     */
    void withdraw(UUID uuid, String playerName, long amount, java.util.function.Consumer<Boolean> callback);

    /**
     * Deposits amount to a player.
     */
    void deposit(UUID uuid, String playerName, long amount, Runnable callback);
}
