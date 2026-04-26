package app.genesix.blocks.bountyhunter;

import app.genesix.blocks.blueprints.commands.BaseCommand;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

public class SetSubcommand extends BaseCommand implements TabCompleter {

    private final BountyManager manager;

    public SetSubcommand(BountyManager manager) {
        this.manager = manager;
    }

    @Override
    public String getName() { return "set"; }

    @Override
    public String getUsage() { return "/bounty set <player> <amount>"; }

    @Override
    public String getDescription() { return "Place a bounty on a player"; }

    @Override
    public String getRequiredPermission() { return "bounty.set"; }

    @Override
    protected boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(manager.getConfig().msgMustBePlayer());
            return true;
        }
        if (args.length < 2) {
            player.sendMessage(Component.text("Usage: " + getUsage()));
            return true;
        }

        String targetName = args[0];
        long amount;
        try {
            amount = Long.parseLong(args[1]);
            if (amount <= 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            player.sendMessage(manager.getConfig().msgInvalidAmount());
            return true;
        }

        // Resolve target
        @SuppressWarnings("deprecation")
        OfflinePlayer target = Bukkit.getOfflinePlayer(targetName);
        if (!target.hasPlayedBefore() && !target.isOnline()) {
            player.sendMessage(manager.getConfig().msgPlayerNotFound(targetName));
            return true;
        }

        UUID placerUuid = player.getUniqueId();
        String placerName = player.getName();
        UUID targetUuid = target.getUniqueId();
        String resolvedName = target.getName() != null ? target.getName() : targetName;

        manager.placeBounty(placerUuid, placerName, targetUuid, resolvedName, amount, outcome -> {
            switch (outcome.result()) {
                case SELF_BOUNTY_DENIED -> player.sendMessage(manager.getConfig().msgSelfDenied());
                case BELOW_MIN -> player.sendMessage(manager.getConfig().msgMinBounty(manager.getConfig().getMinBounty()));
                case ABOVE_MAX -> player.sendMessage(manager.getConfig().msgMaxBounty(manager.getConfig().getMaxBounty()));
                case INSUFFICIENT_FUNDS ->
                    player.sendMessage(manager.getConfig().msgInsufficientFunds(amount, outcome.balance()));
                case SUCCESS ->
                    player.sendMessage(manager.getConfig().msgBountySet(resolvedName, outcome.netAmount()));
                case SUCCESS_WITH_TAX ->
                    player.sendMessage(manager.getConfig().msgBountySetTax(resolvedName, outcome.netAmount(), outcome.tax()));
            }
            // Notify target if online
            if (outcome.result() == BountyManager.PlaceBountyResult.SUCCESS
                    || outcome.result() == BountyManager.PlaceBountyResult.SUCCESS_WITH_TAX) {
                Player online = Bukkit.getPlayer(targetUuid);
                if (online != null && online.isOnline()) {
                    online.sendMessage(manager.getConfig().msgBountyNotified(outcome.netAmount(), placerName));
                }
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
