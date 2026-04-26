package app.genesix.blocks.blueprints;

import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;

import app.genesix.blocks.blueprints.gui.PaginatedGuiHolder;

import org.bstats.bukkit.Metrics;

/**
 * Base plugin class for all Genesix-generated Minecraft plugins.
 *
 * <p>Provides a stable entry point with a single {@link #setup()} hook
 * where the generated subclass registers commands, listeners, config,
 * persistence, and gameplay systems. If the subclass implements
 * {@link Listener}, it is automatically registered for events — do NOT
 * call {@code registerEvents(this, plugin)} manually.</p>
 *
 * <p>Override {@link #setup()} for initialization and {@link #teardown()}
 * for cleanup. Do NOT override {@link #onEnable()} or {@link #onDisable()}.</p>
 *
 * <p><b>Contract:</b> {@code setup()} must only perform lightweight
 * registration (commands, listeners, config). Never block the main thread
 * with I/O or long-running operations here.</p>
 *
 * @since 1.0.0
 */
public abstract class AbstractGenesixPlugin extends JavaPlugin {

    private static AbstractGenesixPlugin instance;

    // bStats plugin ID for genesix Blocks — aggregates usage across all
    // generated plugins. See https://bstats.org
    private static final int BSTATS_SERVICE_ID = 30835;

    /**
     * Returns the singleton plugin instance, or {@code null} if not enabled.
     */
    public static AbstractGenesixPlugin getInstance() {
        return instance;
    }

    /**
     * Final lifecycle hook. Sets the singleton, auto-registers event
     * listeners if the subclass implements {@link Listener}, and calls
     * {@link #setup()}.
     *
     * <p>Do not override; implement {@link #setup()} instead.</p>
     */
    @Override
    public final void onEnable() {
        instance = this;
        log().info("Enabling " + getName() + " v" + getDescription().getVersion());

        // bStats anonymous usage metrics — best effort, never affects plugin startup.
        try {
            new Metrics(this, BSTATS_SERVICE_ID);
        } catch (Exception ignored) {
            // bStats failure must never prevent the plugin from loading.
        }

        if (this instanceof Listener listener) {
            getServer().getPluginManager().registerEvents(listener, this);
        }

        setup();
    }

    /**
     * Final lifecycle hook. Closes any open plugin GUIs, calls
     * {@link #teardown()}, and clears the singleton.
     *
     * <p>Do not override; implement {@link #teardown()} instead.</p>
     */
    @Override
    public final void onDisable() {
        // Close plugin-owned GUIs so players don't see a frozen inventory
        // after hot-reload. Must happen before teardown() closes the DB.
        for (Player player : Bukkit.getOnlinePlayers()) {
            InventoryHolder holder = player.getOpenInventory()
                    .getTopInventory().getHolder(false);
            if (holder instanceof PaginatedGuiHolder) {
                player.closeInventory();
            }
        }

        teardown();
        log().info("Disabling " + getName());
        instance = null;
    }

    /**
     * Register commands, config, persistence, and other plugin setup.
     * Event handlers ({@code @EventHandler} methods on the subclass)
     * are auto-registered — do not register them here.
     */
    protected abstract void setup();

    /**
     * Called before the plugin is disabled. Override to persist state,
     * cancel tasks, or release resources.
     *
     * <p>Default implementation does nothing.</p>
     */
    protected void teardown() {
    }

    /**
     * Convenience accessor for the plugin logger.
     * Accessible from any class with a reference to the plugin instance.
     */
    public Logger log() {
        return getLogger();
    }

    /**
     * Schedule a task to run on the main server thread.
     * Equivalent to {@code Bukkit.getScheduler().runTask(this, task)}.
     * Call from any class that has a reference to the plugin instance.
     */
    public void runSync(Runnable task) {
        Bukkit.getScheduler().runTask(this, task);
    }
}
