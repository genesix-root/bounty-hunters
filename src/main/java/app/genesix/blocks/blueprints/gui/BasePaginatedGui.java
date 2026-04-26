package app.genesix.blocks.blueprints.gui;

import java.util.ArrayList;
import java.util.List;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

/**
 * Blueprint for paginated chest-style GUIs with automatic listener lifecycle.
 *
 * <p>Handles inventory creation with a proper {@link PaginatedGuiHolder},
 * pagination math, navigation buttons, page rendering, and click/close
 * listener management. The agent extends this class and implements:</p>
 * <ul>
 *   <li>{@link #loadItems()} — provide the data to display</li>
 *   <li>{@link #createItemForSlot(Object, int)} — render each entry</li>
 *   <li>{@link #onItemClick(Player, Object, int)} — handle clicks on
 *       content slots (optional — default does nothing)</li>
 * </ul>
 *
 * <h3>Listener lifecycle (handled automatically)</h3>
 * <p>{@link #open(Player)} registers a per-instance click/close listener
 * scoped to the exact {@link PaginatedGuiHolder} created for that call.
 * The listener is automatically unregistered when the player closes the
 * inventory. This prevents stale listener accumulation and ensures
 * multiple players can have the same GUI type open simultaneously
 * without interfering with each other.</p>
 *
 * <p><b>Do NOT register your own InventoryClickEvent / InventoryCloseEvent
 * listeners for this GUI.</b> Override {@link #onItemClick} instead.</p>
 *
 * <p>The GUI uses a 54-slot chest (6 rows). Slots 0–44 display content,
 * and the bottom row (45–53) is reserved for navigation.</p>
 *
 * <p><b>Navigation buttons use {@code Component.text()} with
 * {@code NamedTextColor}</b> — never pass MiniMessage tags like
 * {@code "<red>text"} to {@code Component.text()}, as they render
 * as literal text. Use {@code NamedTextColor} for simple colors.</p>
 *
 * @param <T> the type of data item displayed in each slot
 * @since 1.0.0
 */
public abstract class BasePaginatedGui<T> {

    /** Content slots: 0–44 (5 rows of 9). */
    public static final int PAGE_SIZE = 45;

    private final Plugin plugin;
    private final Component title;
    private List<T> allItems;

    /**
     * @param plugin the owning plugin instance (needed for listener registration)
     * @param title  the default inventory title (use {@code Component.text()} with
     *               {@code NamedTextColor}, not MiniMessage tags). Used by the
     *               default {@link #getTitle(int)} implementation.
     */
    protected BasePaginatedGui(Plugin plugin, Component title) {
        this.plugin = plugin;
        this.title = title;
    }

    // ------------------------------------------------------------------
    // Optional override: dynamic title
    // ------------------------------------------------------------------

    /**
     * Returns the inventory title for the given page.
     *
     * <p>Override to return a page-specific title, e.g.
     * {@code "Bounties (Page " + (page + 1) + ")"}. The default
     * implementation returns the title passed to the constructor.</p>
     *
     * <p>Called once per {@link #open(Player, int)} invocation — a new
     * inventory is created for each page navigation, so the title can
     * change freely without flickering concerns.</p>
     *
     * @param page the 0-based page number being opened
     * @return the title component for this page
     */
    protected Component getTitle(int page) {
        return title;
    }

    // ------------------------------------------------------------------
    // Abstract: agent must implement
    // ------------------------------------------------------------------

    /**
     * Loads all items to display. Called once when the GUI is opened.
     *
     * @return the full list of items (may be larger than one page)
     */
    protected abstract List<T> loadItems();

    /**
     * Loads items asynchronously and delivers them to the callback.
     *
     * <p>Override this when your data comes from a database or other async
     * source. The callback <b>must</b> be invoked on the main server thread
     * (e.g. from a {@code readOnlyAsync} / {@code transactionAsync} callback).
     * The default implementation delegates to {@link #loadItems()} synchronously.</p>
     *
     * <p>Example using {@code BaseDatabaseManager}:</p>
     * <pre>{@code
     * @Override
     * protected void loadItemsAsync(Consumer<List<BountyEntry>> callback) {
     *     db.readOnlyAsync(conn -> {
     *         // runs on DB thread — return raw data
     *         List<BountyEntry> entries = new ArrayList<>();
     *         try (var ps = conn.prepareStatement("SELECT * FROM bounties")) {
     *             var rs = ps.executeQuery();
     *             while (rs.next()) entries.add(BountyEntry.from(rs));
     *         }
     *         return entries;
     *     }, callback);  // callback runs on main thread
     * }
     * }</pre>
     *
     * @param callback receives the loaded items on the main thread
     */
    protected void loadItemsAsync(java.util.function.Consumer<List<T>> callback) {
        callback.accept(loadItems());
    }

    /**
     * Creates the {@link ItemStack} to display for a single data item.
     *
     * <p>Use Adventure {@code Component} API for display names and lore.
     * Always disable italics on custom text:
     * {@code .decoration(TextDecoration.ITALIC, false)}</p>
     *
     * @param item  the data item
     * @param index the index in the full list (0-based)
     * @return the item stack to place in the GUI slot
     */
    protected abstract ItemStack createItemForSlot(T item, int index);

    // ------------------------------------------------------------------
    // Optional override: handle content slot clicks
    // ------------------------------------------------------------------

    /**
     * Called when a player clicks a content slot (0–44) that contains an item.
     *
     * <p>Override this to handle item selection, detail views, purchases, etc.
     * The default implementation does nothing. Navigation clicks (prev/next/close)
     * are handled automatically by the blueprint and do NOT trigger this method.</p>
     *
     * <p>This runs on the main server thread. For DB operations, use
     * {@code readOnlyAsync} / {@code transactionAsync} from your database manager.</p>
     *
     * @param player the player who clicked
     * @param item   the data item in the clicked slot
     * @param index  the index in the full item list (0-based, accounts for page offset)
     */
    protected void onItemClick(Player player, T item, int index) {
        // Default: no action. Override in subclass for custom behavior.
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /**
     * Opens the GUI for the given player at page 0.
     *
     * <p>Registers a per-instance click/close listener scoped to the
     * holder created for this call. The listener is automatically
     * unregistered when the player closes the inventory.</p>
     */
    public void open(Player player) {
        open(player, 0);
    }

    /**
     * Opens the GUI asynchronously: loads items off the main thread via
     * {@link #loadItemsAsync}, then opens the inventory on the main thread.
     *
     * <p>Use this instead of {@link #open(Player)} when {@link #loadItems()}
     * performs database queries or other blocking I/O. The player sees the
     * GUI only after data is ready — no main-thread freeze.</p>
     *
     * <p>If the player disconnects before data arrives, the open is silently
     * skipped.</p>
     *
     * @param player the player to open the GUI for
     */
    public void openAsync(Player player) {
        openAsync(player, 0);
    }

    /**
     * Opens the GUI asynchronously at the specified page.
     *
     * @param player the player to open the GUI for
     * @param page   the page number (0-based)
     * @see #openAsync(Player)
     */
    public void openAsync(Player player, int page) {
        loadItemsAsync(items -> {
            if (!player.isOnline()) return;
            allItems = items != null ? items : new ArrayList<>();
            // open() will skip loadItems() because allItems is already set
            open(player, page);
        });
    }

    /**
     * Opens the GUI for the given player at the specified page.
     *
     * <p>Registers a per-instance click/close listener scoped to the
     * holder created for this call. The listener handles navigation
     * (prev/next/close) and delegates content slot clicks to
     * {@link #onItemClick(Player, Object, int)}. The listener is
     * automatically unregistered when the player closes the inventory.</p>
     *
     * @param page the page number (0-based)
     */
    public void open(Player player, int page) {
        if (allItems == null) {
            allItems = loadItems();
        }

        PaginatedGuiHolder holder = new PaginatedGuiHolder(54, getTitle(page));
        holder.setPage(page);

        renderPage(holder, page);

        // Register scoped listener — auto-unregisters on close
        Bukkit.getPluginManager().registerEvents(
            new GuiListener(holder), plugin);

        player.openInventory(holder.getInventory());
    }

    /**
     * Re-renders a page into an existing holder's inventory.
     */
    private void renderPage(PaginatedGuiHolder holder, int page) {
        Inventory inv = holder.getInventory();
        inv.clear();

        if (allItems == null) {
            allItems = loadItems();
        }

        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, allItems.size());

        for (int i = start; i < end; i++) {
            inv.setItem(i - start, createItemForSlot(allItems.get(i), i));
        }

        int maxPage = maxPage();

        // Navigation buttons — using Component.text() with NamedTextColor (NOT MiniMessage tags)
        if (page > 0) {
            inv.setItem(PaginatedGuiHolder.PREV_SLOT, createNavItem(Material.ARROW,
                Component.text("Previous Page", NamedTextColor.RED)
                    .decoration(TextDecoration.ITALIC, false)));
        }

        inv.setItem(PaginatedGuiHolder.CLOSE_SLOT, createNavItem(Material.BARRIER,
            Component.text("Close", NamedTextColor.RED)
                .decoration(TextDecoration.ITALIC, false)));

        if (page < maxPage) {
            inv.setItem(PaginatedGuiHolder.NEXT_SLOT, createNavItem(Material.ARROW,
                Component.text("Next Page", NamedTextColor.GREEN)
                    .decoration(TextDecoration.ITALIC, false)));
        }
    }

    /**
     * Returns the total number of items loaded, or 0 if not yet opened.
     */
    public int getItemCount() {
        return allItems != null ? allItems.size() : 0;
    }

    /**
     * Returns the maximum page index (0-based). Returns 0 if no items.
     */
    private int maxPage() {
        return Math.max(0, (getItemCount() - 1) / PAGE_SIZE);
    }

    // ------------------------------------------------------------------
    // Internal
    // ------------------------------------------------------------------

    private ItemStack createNavItem(Material material, Component name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        item.setItemMeta(meta);
        return item;
    }

    /**
     * Per-instance listener scoped to a specific {@link PaginatedGuiHolder}.
     *
     * <p>Handles navigation (prev/next/close) and delegates content slot
     * clicks to {@link #onItemClick}. Automatically unregisters itself
     * when the inventory is closed, preventing stale listener accumulation.</p>
     *
     * <p><b>Do NOT create your own InventoryClickEvent / InventoryCloseEvent
     * listeners for paginated GUIs.</b> This inner listener handles everything.
     * Override {@link #onItemClick} for custom content slot behavior.</p>
     */
    private class GuiListener implements Listener {
        private final PaginatedGuiHolder holder;

        GuiListener(PaginatedGuiHolder holder) {
            this.holder = holder;
        }

        @EventHandler
        void onClick(InventoryClickEvent event) {
            Inventory clicked = event.getClickedInventory();
            if (clicked == null || clicked.getHolder(false) != this.holder) return;

            event.setCancelled(true);

            if (!(event.getWhoClicked() instanceof Player player)) return;

            int slot = event.getRawSlot();
            int currentPage = holder.getPage();
            int maxPage = maxPage();

            if (slot == PaginatedGuiHolder.PREV_SLOT && currentPage > 0) {
                // open() registers a new listener. Paper fires InventoryCloseEvent
                // synchronously when openInventory() is called, so the old listener's
                // onClose unregisters it before the new one is registered — no leak.
                open(player, currentPage - 1);
            } else if (slot == PaginatedGuiHolder.NEXT_SLOT && currentPage < maxPage) {
                open(player, currentPage + 1);
            } else if (slot == PaginatedGuiHolder.CLOSE_SLOT) {
                // closeInventory() fires InventoryCloseEvent on this tick,
                // which triggers onClose() and unregisters this listener.
                player.closeInventory();
            } else if (slot >= 0 && slot < PAGE_SIZE) {
                int index = currentPage * PAGE_SIZE + slot;
                if (allItems != null && index < allItems.size()) {
                    onItemClick(player, allItems.get(index), index);
                }
            }
        }

        @EventHandler
        void onClose(InventoryCloseEvent event) {
            if (event.getInventory().getHolder(false) != this.holder) return;
            HandlerList.unregisterAll(this);
        }
    }
}
