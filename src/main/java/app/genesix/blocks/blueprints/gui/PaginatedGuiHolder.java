package app.genesix.blocks.blueprints.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * Custom {@link InventoryHolder} for paginated GUIs.
 *
 * <p>The inventory is created in the constructor with {@code this} as the
 * holder, ensuring {@link #getInventory()} always returns a valid reference.
 * This is the correct pattern — never pass {@code null} as the holder.</p>
 *
 * <p>{@link BasePaginatedGui} creates one holder per {@code open()} call and
 * registers a listener scoped to this exact instance via reference equality
 * ({@code == holder}). This ensures multiple players can have the same GUI
 * type open simultaneously without listener cross-talk.</p>
 *
 * <p><b>Do NOT use {@code instanceof PaginatedGuiHolder} to identify GUI
 * clicks.</b> The blueprint's built-in listener already handles this with
 * proper instance scoping. Override {@link BasePaginatedGui#onItemClick}
 * for custom content slot behavior.</p>
 *
 * @since 1.0.0
 */
public class PaginatedGuiHolder implements InventoryHolder {

    /** Navigation slot: previous page button (bottom-left). */
    public static final int PREV_SLOT = 45;
    /** Navigation slot: close button (bottom-center). */
    public static final int CLOSE_SLOT = 49;
    /** Navigation slot: next page button (bottom-right). */
    public static final int NEXT_SLOT = 53;

    private final Inventory inventory;
    private int page;

    /**
     * Creates a holder with its own inventory.
     *
     * @param size  inventory size (must be a multiple of 9, typically 54)
     * @param title the inventory title component
     */
    public PaginatedGuiHolder(int size, Component title) {
        this.inventory = Bukkit.createInventory(this, size, title);
        this.page = 0;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /**
     * Returns the current page index (0-based).
     */
    public int getPage() {
        return page;
    }

    /**
     * Sets the current page index (0-based).
     */
    public void setPage(int page) {
        this.page = page;
    }
}
