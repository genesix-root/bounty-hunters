package app.genesix.blocks.bountyhunter;

import app.genesix.blocks.blueprints.commands.BaseCommand;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

public class CheckSubcommand extends BaseCommand implements TabCompleter {

    private final BountyManager manager;

    public CheckSubcommand(BountyManager manager) {
        this.manager = manager;
    }

    @Override
    public String getName() { return "check"; }

    @Override
    public String getUsage() { return "/bounty check <player>"; }

    @Override
    public String getDescription() { return "Check bounty on a player"; }

    @Override
    public String getRequiredPermission() { return "bounty.check"; }

    @Override
    protected boolean execute(CommandSender sender, String label, String[] args) {
        if (args.length < 1) {
            sender.sendMessage("Usage: " + getUsage());
            return true;
        }
        String targetName = args[0];
        @SuppressWarnings("deprecation")
        OfflinePlayer target = Bukkit.getOfflinePlayer(targetName);
        if (!target.hasPlayedBefore() && !target.isOnline()) {
            sender.sendMessage(manager.getConfig().msgPlayerNotFound(targetName));
            return true;
        }
        UUID targetUuid = target.getUniqueId();
        String resolvedName = target.getName() != null ? target.getName() : targetName;

        manager.getDatabase().getBountyAsync(targetUuid, entry -> {
            if (entry == null) {
                sender.sendMessage(manager.getConfig().msgNoBounty(resolvedName));
            } else {
                sender.sendMessage(manager.getConfig().msgBountyCheck(resolvedName, entry.totalAmount()));
            }
        });
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(n -> n.toLowerCase().startsWith(args[0].toLowerCase()))
                .toList();
        }
        return List.of();
    }
}
