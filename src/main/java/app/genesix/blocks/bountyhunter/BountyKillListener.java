package app.genesix.blocks.bountyhunter;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;

public class BountyKillListener implements Listener {

    private final BountyManager manager;

    public BountyKillListener(BountyManager manager) {
        this.manager = manager;
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        Entity victim = event.getEntity();
        // Only care about player deaths
        if (!(victim instanceof Player victimPlayer)) return;
        // Skip Citizens NPCs
        if (victim.hasMetadata("NPC")) return;

        Player killer = victimPlayer.getKiller();
        if (killer == null) return;
        // Skip NPC killers
        if (killer.hasMetadata("NPC")) return;

        String killerName = killer.getName();
        String victimName = victimPlayer.getName();

        // Capture UUIDs on main thread before going async
        java.util.UUID killerUuid = killer.getUniqueId();
        java.util.UUID victimUuid = victimPlayer.getUniqueId();

        manager.onPlayerKill(killerUuid, killerName, victimUuid, victimName);
    }
}
