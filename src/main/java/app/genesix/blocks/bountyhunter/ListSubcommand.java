package app.genesix.blocks.bountyhunter;

import app.genesix.blocks.blueprints.commands.BaseCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public class ListSubcommand extends BaseCommand {

    private final BountyManager manager;
    private final Plugin plugin;

    public ListSubcommand(Plugin plugin, BountyManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public String getName() { return "list"; }

    @Override
    public String getUsage() { return "/bounty list"; }

    @Override
    public String getDescription() { return "View all active bounties"; }

    @Override
    public String getRequiredPermission() { return "bounty.list"; }

    @Override
    protected boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(manager.getConfig().msgMustBePlayer());
            return true;
        }
        // Check if there are any bounties first to show a nice message
        manager.getDatabase().loadAllBountiesAsync(entries -> {
            if (entries == null || entries.isEmpty()) {
                player.sendMessage(manager.getConfig().msgListEmpty());
                return;
            }
            // Open GUI on next tick (inside async callback, already on main thread from blueprint)
            new BountyListGui(plugin, manager).openAsync(player);
        });
        return true;
    }
}
