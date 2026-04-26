package app.genesix.blocks.blueprints.data;

import java.util.List;
import java.util.logging.Logger;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

/**
 * Blueprint for plugin configuration management.
 *
 * <p>Wraps Bukkit's {@link FileConfiguration} with typed getters, default
 * fallbacks, and a message system using MiniMessage for player-facing text.
 * Generated plugins extend this class and define their config keys as
 * constants.</p>
 *
 * <p>Call {@link #load()} once during plugin startup (in {@code setup()}).
 * Call {@link #reload()} from a reload command. The plugin's {@code config.yml}
 * is saved with defaults on first run via {@code saveDefaultConfig()}.</p>
 *
 * @since 1.0.0
 */
public abstract class BaseConfigManager {

    private final Plugin plugin;
    private final Logger logger;
    private FileConfiguration config;

    /**
     * @param plugin the owning plugin instance
     */
    protected BaseConfigManager(Plugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /**
     * Saves default config.yml (if not present) and loads it.
     * Call once in {@code setup()}.
     */
    public void load() {
        plugin.saveDefaultConfig();
        config = plugin.getConfig();
        logger.info("Configuration loaded.");
    }

    /**
     * Reloads config.yml from disk. Call from a reload command.
     */
    public void reload() {
        plugin.reloadConfig();
        config = plugin.getConfig();
        logger.info("Configuration reloaded.");
    }

    // ------------------------------------------------------------------
    // Typed getters with defaults
    // ------------------------------------------------------------------

    /** Get a string value, falling back to {@code def} if missing. */
    protected String getString(String path, String def) {
        return config.getString(path, def);
    }

    /** Get an int value, falling back to {@code def} if missing. */
    protected int getInt(String path, int def) {
        return config.getInt(path, def);
    }

    /** Get a long value, falling back to {@code def} if missing. */
    protected long getLong(String path, long def) {
        return config.getLong(path, def);
    }

    /** Get a double value, falling back to {@code def} if missing. */
    protected double getDouble(String path, double def) {
        return config.getDouble(path, def);
    }

    /** Get a boolean value, falling back to {@code def} if missing. */
    protected boolean getBoolean(String path, boolean def) {
        return config.getBoolean(path, def);
    }

    /** Get a string list, falling back to empty list if missing. */
    protected List<String> getStringList(String path) {
        return config.getStringList(path);
    }

    // ------------------------------------------------------------------
    // Message helpers (MiniMessage)
    // ------------------------------------------------------------------

    /**
     * Get a player-facing message as an Adventure {@link Component}.
     *
     * <p>Reads the message string from config at {@code path}. If missing,
     * uses {@code def}. The string is parsed with MiniMessage, supporting
     * tags like {@code <green>}, {@code <bold>}, {@code <hover>}, etc.</p>
     *
     * <p>Use {@code .replaceText()} on the returned Component to substitute
     * placeholders like {@code {player}} or {@code {amount}}.</p>
     *
     * @param path the config path for the message
     * @param def  default MiniMessage string if config key is missing
     * @return the parsed Component
     */
    protected Component message(String path, String def) {
        String raw = config.getString(path, def);
        return MiniMessage.miniMessage().deserialize(raw);
    }

    /**
     * Get a player-facing message with placeholder substitution.
     *
     * <p>Works like {@link #message(String, String)} but additionally
     * replaces placeholders in the parsed Component. Replacements are
     * provided as alternating key-value pairs:</p>
     *
     * <pre>{@code
     * Component msg = message("messages.success",
     *     "<green>Set <gold>{amount}</gold> on <white>{target}</white>!",
     *     "{target}", targetName,
     *     "{amount}", String.valueOf(amount));
     * }</pre>
     *
     * <p>Placeholders use {@code {name}} convention. Each key in the
     * {@code replacements} array is matched literally in the Component
     * and replaced with the following value string.</p>
     *
     * @param path         the config path for the message
     * @param def          default MiniMessage string if config key is missing
     * @param replacements alternating key-value pairs ({@code {key}, value, ...}).
     *                     Must have an even number of elements.
     * @return the parsed Component with all placeholders substituted
     * @throws IllegalArgumentException if replacements has an odd number of elements
     */
    protected Component message(String path, String def, String... replacements) {
        if (replacements.length == 0) {
            return message(path, def);
        }
        if (replacements.length % 2 != 0) {
            throw new IllegalArgumentException(
                "Replacements must be key-value pairs (even number of arguments)");
        }

        Component result = message(path, def);
        for (int i = 0; i < replacements.length; i += 2) {
            String key = replacements[i];
            String value = replacements[i + 1];
            result = result.replaceText(b -> b.matchLiteral(key).replacement(value));
        }
        return result;
    }

    // ------------------------------------------------------------------
    // Access
    // ------------------------------------------------------------------

    /** Returns the raw Bukkit FileConfiguration for advanced use. */
    protected FileConfiguration raw() {
        return config;
    }

    /** Returns the plugin logger. */
    protected Logger log() {
        return logger;
    }

    /** Returns the owning plugin. */
    protected Plugin getPlugin() {
        return plugin;
    }
}
