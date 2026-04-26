package app.genesix.blocks.bountyhunter;

import app.genesix.blocks.blueprints.commands.SubcommandGroup;
import org.bukkit.plugin.Plugin;

public class BountyCommand extends SubcommandGroup {

    public BountyCommand(Plugin plugin, BountyManager manager) {
        registerSubcommand(new SetSubcommand(manager));
        registerSubcommand(new ListSubcommand(plugin, manager));
        registerSubcommand(new TopSubcommand(manager));
        registerSubcommand(new CheckSubcommand(manager));
        registerSubcommand(new BalanceSubcommand(manager));
    }

    @Override
    public String getName() { return "bounty"; }

    @Override
    public String getUsage() { return "/bounty <subcommand>"; }

    @Override
    public String getDescription() { return "Bounty hunter commands"; }
}
