package app.genesix.blocks.bountyhunter;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Vault-backed economy provider.
 * ONLY instantiated when Vault + economy provider are present.
 * Never imported from unconditionally-loaded classes.
 */
public class VaultEconomyProvider implements EconomyProvider {

    private final Economy economy;
    private final Plugin plugin;

    public VaultEconomyProvider(Plugin plugin, Economy economy) {
        this.plugin = plugin;
        this.economy = economy;
    }

    /**
     * Attempts to load Vault economy. Returns null if Vault or provider is absent.
     */
    public static VaultEconomyProvider tryCreate(Plugin plugin) {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) return null;
        RegisteredServiceProvider<Economy> rsp =
            Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return null;
        return new VaultEconomyProvider(plugin, rsp.getProvider());
    }

    @Override
    public boolean isVault() { return true; }

    @Override
    public void getBalance(UUID uuid, Consumer<Long> callback) {
        // Vault balance queries are synchronous; run on main thread directly
        OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
        long balance = (long) economy.getBalance(op);
        callback.accept(balance);
    }

    @Override
    public void withdraw(UUID uuid, String playerName, long amount, Consumer<Boolean> callback) {
        OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
        double current = economy.getBalance(op);
        if (current < amount) {
            callback.accept(false);
            return;
        }
        economy.withdrawPlayer(op, (double) amount);
        callback.accept(true);
    }

    @Override
    public void deposit(UUID uuid, String playerName, long amount, Runnable callback) {
        OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
        economy.depositPlayer(op, (double) amount);
        callback.run();
    }
}
