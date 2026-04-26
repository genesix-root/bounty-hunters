package app.genesix.blocks.bountyhunter;

import app.genesix.blocks.blueprints.commands.BaseCommand;
import org.bukkit.command.CommandSender;

public class TopSubcommand extends BaseCommand {

    private final BountyManager manager;

    public TopSubcommand(BountyManager manager) {
        this.manager = manager;
    }

    @Override
    public String getName() { return "top"; }

    @Override
    public String getUsage() { return "/bounty top"; }

    @Override
    public String getDescription() { return "View top bounty hunters"; }

    @Override
    public String getRequiredPermission() { return "bounty.top"; }

    @Override
    protected boolean execute(CommandSender sender, String label, String[] args) {
        manager.getDatabase().getTopHuntersAsync(5, hunters -> {
            sender.sendMessage(manager.getConfig().msgTopHeader());
            if (hunters == null || hunters.isEmpty()) {
                sender.sendMessage(manager.getConfig().msgTopEmpty());
                return;
            }
            for (int i = 0; i < hunters.size(); i++) {
                BountyDatabase.HunterEntry h = hunters.get(i);
                sender.sendMessage(manager.getConfig().msgTopEntry(i + 1, h.hunterName(), h.totalCollected()));
            }
        });
        return true;
    }
}
