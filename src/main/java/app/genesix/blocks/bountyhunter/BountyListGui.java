package app.genesix.blocks.bountyhunter;

import app.genesix.blocks.blueprints.gui.BasePaginatedGui;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.function.Consumer;

public class BountyListGui extends BasePaginatedGui<BountyEntry> {

    private final BountyManager manager;

    public BountyListGui(Plugin plugin, BountyManager manager) {
        super(plugin, Component.text(manager.getConfig().getGuiTitle(), NamedTextColor.GOLD));
        this.manager = manager;
    }

    @Override
    protected Component getTitle(int page) {
        String base = manager.getConfig().getGuiTitle();
        return Component.text(base + " (Page " + (page + 1) + ")", NamedTextColor.GOLD)
            .decoration(TextDecoration.ITALIC, false);
    }

    @Override
    protected List<BountyEntry> loadItems() {
        // Synchronous fallback — not used since we override loadItemsAsync
        return List.of();
    }

    @Override
    protected void loadItemsAsync(Consumer<List<BountyEntry>> callback) {
        manager.getDatabase().loadAllBountiesAsync(callback);
    }

    @Override
    protected ItemStack createItemForSlot(BountyEntry entry, int index) {
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(entry.targetUuid()));
        meta.displayName(Component.text(entry.targetName(), NamedTextColor.YELLOW)
            .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
            Component.text("Bounty: ", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)
                .append(Component.text(entry.totalAmount() + " coins", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false)),
            Component.text("Placers: ", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)
                .append(Component.text(String.valueOf(entry.bountyCount()), NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)),
            Component.empty(),
            Component.text("Click for details", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false)
        ));
        skull.setItemMeta(meta);
        return skull;
    }

    @Override
    protected void onItemClick(Player player, BountyEntry entry, int index) {
        player.sendMessage(manager.getConfig().msgGuiClickInfo(
            entry.targetName(), entry.totalAmount(), entry.bountyCount()));
    }
}
