package app.genesix.blocks.bountyhunter;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Central business logic for placing, collecting, and querying bounties.
 * All DB operations are routed through BountyDatabase; economy ops through EconomyProvider.
 */
public class BountyManager {

    private final Plugin plugin;
    private final BountyDatabase db;
    private final BountyConfig config;
    private final EconomyProvider economy;

    public BountyManager(Plugin plugin, BountyDatabase db, BountyConfig config, EconomyProvider economy) {
        this.plugin = plugin;
        this.db = db;
        this.config = config;
        this.economy = economy;
    }

    public EconomyProvider getEconomy() { return economy; }

    /**
     * Result for placeBounty; carries enough data for the callback to produce messages.
     */
    public enum PlaceBountyResult {
        SUCCESS, SUCCESS_WITH_TAX, INSUFFICIENT_FUNDS, BELOW_MIN, ABOVE_MAX, SELF_BOUNTY_DENIED
    }

    public record PlaceBountyOutcome(PlaceBountyResult result, long netAmount, long tax, long balance) {}

    /**
     * Attempts to place a bounty. Handles economy deduction, tax, and DB merge.
     * Callback fires on the main thread.
     */
    public void placeBounty(UUID placerUuid, String placerName, UUID targetUuid, String targetName,
                            long amount, Consumer<PlaceBountyOutcome> callback) {
        int min = config.getMinBounty();
        int max = config.getMaxBounty();

        if (!config.isAllowSelfBounties() && placerUuid.equals(targetUuid)) {
            callback.accept(new PlaceBountyOutcome(PlaceBountyResult.SELF_BOUNTY_DENIED, 0, 0, 0));
            return;
        }
        if (amount < min) {
            callback.accept(new PlaceBountyOutcome(PlaceBountyResult.BELOW_MIN, 0, 0, 0));
            return;
        }
        if (amount > max) {
            callback.accept(new PlaceBountyOutcome(PlaceBountyResult.ABOVE_MAX, 0, 0, 0));
            return;
        }

        // Compute tax
        double taxPct = config.getTaxPercentage();
        long tax = (long) (amount * taxPct / 100.0);
        long netAmount = amount - tax;

        // Withdraw from placer (full amount including tax)
        economy.withdraw(placerUuid, placerName, amount, success -> {
            if (!success) {
                // Need to pass current balance for the error message
                economy.getBalance(placerUuid, balance ->
                    callback.accept(new PlaceBountyOutcome(PlaceBountyResult.INSUFFICIENT_FUNDS, 0, 0, balance))
                );
                return;
            }
            // Write bounty to DB
            db.transactionAsync(conn -> {
                db.mergeBounty(conn, targetUuid, targetName, netAmount);
                return netAmount;
            }, net -> {
                PlaceBountyResult res = tax > 0 ? PlaceBountyResult.SUCCESS_WITH_TAX : PlaceBountyResult.SUCCESS;
                callback.accept(new PlaceBountyOutcome(res, netAmount, tax, 0));
            });
        });
    }

    /**
     * Called when a player kills a target with an active bounty.
     * Atomically removes the bounty, updates hunter stats, pays the killer.
     * Fires broadcast and sound on the main thread.
     */
    public void onPlayerKill(UUID killerUuid, String killerName, UUID victimUuid, String victimName) {
        db.transactionAsync(conn -> {
            BountyEntry entry = db.removeBounty(conn, victimUuid);
            if (entry == null || entry.totalAmount() == 0) return null;
            db.updateHunterStats(conn, killerUuid, killerName, entry.totalAmount());
            return entry;
        }, entry -> {
            if (entry == null) return;
            // Deposit reward to killer
            economy.deposit(killerUuid, killerName, entry.totalAmount(), () -> {
                // Notify killer
                Player killer = Bukkit.getPlayer(killerUuid);
                if (killer != null && killer.isOnline()) {
                    killer.sendMessage(config.msgBountyCollected(entry.totalAmount(), victimName));
                    killer.playSound(killer.getLocation(), Sound.ENTITY_ENDER_DRAGON_DEATH, 1.0f, 1.0f);
                }
                // Broadcast server-wide
                Component broadcast = config.msgBountyBroadcast(killerName, victimName, entry.totalAmount());
                Bukkit.broadcast(broadcast);
            });
        });
    }

    public BountyDatabase getDatabase() { return db; }
    public BountyConfig getConfig() { return config; }
}
