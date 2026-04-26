package app.genesix.blocks.bountyhunter;

import app.genesix.blocks.blueprints.commands.BaseCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class BalanceSubcommand extends BaseCommand {

    private final BountyManager manager;

    public BalanceSubcommand(BountyManager manager) {
        this.manager = manager;
    }

    @Override
    public String getName() { return "balance"; }

    @Override
    public String getUsage() { return "/bounty balance"; }

    @Override
    public String getDescription() { return "Check your coin balance"; }

    @Override
    public String getRequiredPermission() { return "bounty.balance"; }

    @Override
    protected boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(manager.getConfig().msgMustBePlayer());
            return true;
        }
        manager.getEconomy().getBalance(player.getUniqueId(), balance ->
            player.sendMessage(manager.getConfig().msgBalance(balance))
        );
        return true;
    }
}
