package app.genesix.blocks.blueprints.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import app.genesix.blocks.blueprints.AbstractGenesixPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

/**
 * Foundation blueprint for all plugin commands.
 *
 * <p>Wraps Bukkit's {@link CommandExecutor} with centralized permission
 * checking and error handling. Subclasses implement {@link #execute} and
 * optionally override permission or error hooks.</p>
 *
 * <p>Subclasses should also optionally implement
 * {@link org.bukkit.command.TabCompleter} to provide tab completion.
 * {@link SubcommandGroup} handles tab completion dispatching automatically
 * for child subcommands that implement {@code TabCompleter}.</p>
 *
 * <p><b>Tab completion guidance:</b> Any command that accepts a player name,
 * material, entity type, or other enumerable argument should implement
 * {@link org.bukkit.command.TabCompleter}. Use
 * {@code StringUtil.copyPartialMatches()} for filtering. For player name
 * arguments, iterate {@code Bukkit.getOnlinePlayers()} and collect names.
 * Without tab completion, players must type names exactly — a poor UX.</p>
 *
 * <p><b>Example usage:</b></p>
 * <pre>{@code
 * public class InfoCommand extends BaseCommand {
 *
 *     @Override
 *     public String getName() { return "info"; }
 *
 *     @Override
 *     public String getUsage() { return "/myplugin info"; }
 *
 *     @Override
 *     public String getDescription() { return "Shows plugin information."; }
 *
 *     @Override
 *     protected String getRequiredPermission() { return "myplugin.info"; }
 *
 *     @Override
 *     protected boolean execute(CommandSender sender, String label, String[] args) {
 *         sender.sendMessage(Component.text("Plugin v1.0", NamedTextColor.GREEN));
 *         return true;
 *     }
 * }
 * }</pre>
 *
 * @since 1.0.0
 */
public abstract class BaseCommand implements CommandExecutor {

    // ------------------------------------------------------------------
    // Bukkit entry point (final — do not override)
    // ------------------------------------------------------------------

    /**
     * Entry point called by Bukkit. Handles permission checks and error
     * recovery, then delegates to {@link #execute}.
     *
     * <p>This method is final. Do not override it in subclasses.</p>
     */
    @Override
    public final boolean onCommand(CommandSender sender, Command command,
                                   String label, String[] args) {
        return dispatch(sender, label, args);
    }

    /**
     * Internal dispatcher used both by Bukkit (via {@link #onCommand}) and
     * by {@link SubcommandGroup} when routing to child commands.
     *
     * <p>Using this method internally avoids passing {@code null} as the
     * {@link Command} parameter, which would violate the {@code @NotNull}
     * contract of {@link CommandExecutor#onCommand}.</p>
     */
    final boolean dispatch(CommandSender sender, String label, String[] args) {
        if (!checkPermission(sender)) {
            onNoPermission(sender);
            return true;
        }

        try {
            return execute(sender, label, args);
        } catch (Exception e) {
            onError(sender, e);
            return true;
        }
    }

    // ------------------------------------------------------------------
    // Identity — agent must implement
    // ------------------------------------------------------------------

    /**
     * The primary name of this command or subcommand (lowercase, no spaces).
     *
     * <p>Used by {@link SubcommandGroup} to build help messages and by
     * the agent to auto-generate usage strings.</p>
     *
     * <p>Examples: {@code "create"}, {@code "delete"}, {@code "info"}.</p>
     *
     * @return primary name, never {@code null}
     */
    public abstract String getName();

    /**
     * Full usage string shown in help output and error messages.
     *
     * <p>Must include the leading slash and all arguments, e.g.
     * {@code "/myplugin create <name>"}. Use {@code <required>} and
     * {@code [optional]} notation.</p>
     *
     * @return usage string, never {@code null}
     */
    public abstract String getUsage();

    /**
     * One-line description shown in help output.
     *
     * @return description string, never {@code null}
     */
    public abstract String getDescription();

    // ------------------------------------------------------------------
    // Abstract: agent must implement
    // ------------------------------------------------------------------

    /**
     * Core command logic. Implement this in the generated subclass.
     *
     * <p>Always return {@code true} when you handle the command yourself
     * (even on error). Return {@code false} only if you want Bukkit to
     * print the {@code plugin.yml} usage — and only if you have NOT
     * already sent a message.</p>
     *
     * @param sender the command sender (may be console or player)
     * @param label  the alias used to invoke the command (use in usage strings)
     * @param args   command arguments
     * @return {@code true} if the command was handled
     */
    protected abstract boolean execute(CommandSender sender, String label,
                                       String[] args);

    // ------------------------------------------------------------------
    // Extension points: agent may override
    // ------------------------------------------------------------------

    /**
     * Returns the permission node required to run this command.
     *
     * <p>Default returns {@code null}, meaning no permission is required.
     * An empty string is treated the same as {@code null}.</p>
     *
     * @return permission string, or {@code null}/{@code ""} for unrestricted
     */
    protected String getRequiredPermission() {
        return null;
    }

    /**
     * Called when the sender lacks the required permission.
     * Default sends a red "no permission" message via Adventure API.
     */
    protected void onNoPermission(CommandSender sender) {
        sender.sendMessage(
            Component.text("You do not have permission to use this command.",
                           NamedTextColor.RED));
    }

    /**
     * Called when the sender is not a {@link Player} but the command
     * requires one. Default sends a red "players only" message. Override
     * to customize or add console-specific fallback behavior.
     */
    protected void onNonPlayerSender(CommandSender sender) {
        sender.sendMessage(
            Component.text("Only players can use this command.",
                           NamedTextColor.RED));
    }

    /**
     * Called when an unhandled exception occurs during {@link #execute}.
     * Sends a red generic error message and logs the full stack trace at SEVERE.
     */
    protected void onError(CommandSender sender, Exception e) {
        sender.sendMessage(
            Component.text("An internal error occurred. Please contact an admin.",
                           NamedTextColor.RED));
        log().log(Level.SEVERE,
                  "Unhandled exception in command '" + getName() + "'", e);
    }

    // ------------------------------------------------------------------
    // Convenience helpers
    // ------------------------------------------------------------------

    /** Returns the active plugin instance. */
    protected AbstractGenesixPlugin plugin() {
        return AbstractGenesixPlugin.getInstance();
    }

    /**
     * Returns the plugin logger, falling back to a JUL logger if the plugin
     * instance is unavailable (e.g. during shutdown or unit tests).
     */
    protected Logger log() {
        AbstractGenesixPlugin inst = AbstractGenesixPlugin.getInstance();
        return inst != null
               ? inst.getLogger()
               : Logger.getLogger(getClass().getName());
    }

    /**
     * Validates that the sender is a {@link Player}.
     *
     * <p>If not, calls {@link #onNonPlayerSender} and returns {@code false}.
     * Use the pattern:</p>
     * <pre>{@code
     * if (!requirePlayer(sender)) return true;
     * Player player = (Player) sender;
     * }</pre>
     *
     * @param sender the command sender to check
     * @return {@code true} if the sender is a player
     */
    protected boolean requirePlayer(CommandSender sender) {
        if (!(sender instanceof Player)) {
            onNonPlayerSender(sender);
            return false;
        }
        return true;
    }

    /**
     * Validates that at least {@code min} arguments were provided.
     *
     * <p>If insufficient, sends a yellow usage message and returns
     * {@code false}. Always prefer this overload over the bare
     * {@code requireArgs(sender, args, min)} to produce clear,
     * context-specific messages.</p>
     *
     * <p>Usage example:</p>
     * <pre>{@code
     * if (!requireArgs(sender, args, 1, getUsage())) return true;
     * }</pre>
     *
     * @param sender the command sender
     * @param args   the arguments array
     * @param min    minimum required argument count
     * @param usage  full usage string shown in the error (e.g. getUsage())
     * @return {@code true} if enough arguments are present
     */
    protected boolean requireArgs(CommandSender sender, String[] args,
                                  int min, String usage) {
        if (args.length < min) {
            sender.sendMessage(
                Component.text("Usage: " + usage, NamedTextColor.YELLOW));
            return false;
        }
        return true;
    }

    /**
     * Convenience overload that uses {@link #getUsage()} automatically.
     */
    protected boolean requireArgs(CommandSender sender, String[] args, int min) {
        return requireArgs(sender, args, min, getUsage());
    }

    // ------------------------------------------------------------------
    // Tab completion helpers
    // ------------------------------------------------------------------

    /**
     * Returns tab completion suggestions for online player names.
     *
     * <p>Use this in a {@link org.bukkit.command.TabCompleter} implementation
     * to suggest player names for arguments that accept a player. Example:</p>
     *
     * <pre>{@code
     * @Override
     * public List<String> onTabComplete(CommandSender sender, Command cmd,
     *                                    String alias, String[] args) {
     *     if (args.length == 1) return suggestOnlinePlayers(args[0]);
     *     return Collections.emptyList();
     * }
     * }</pre>
     *
     * @param partial the partial text the player has typed so far
     * @return sorted list of matching online player names
     */
    protected List<String> suggestOnlinePlayers(String partial) {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            names.add(p.getName());
        }
        List<String> completions = new ArrayList<>();
        StringUtil.copyPartialMatches(partial, names, completions);
        Collections.sort(completions);
        return completions;
    }

    /**
     * Returns tab completion suggestions filtered from a list of candidates.
     *
     * <p>Use this for any argument with a known set of valid values
     * (enum names, config keys, subcommand names, etc.).</p>
     *
     * @param partial    the partial text the player has typed so far
     * @param candidates the full list of valid values
     * @return sorted list of matching candidates
     */
    protected List<String> suggestMatching(String partial, List<String> candidates) {
        List<String> completions = new ArrayList<>();
        StringUtil.copyPartialMatches(partial, candidates, completions);
        Collections.sort(completions);
        return completions;
    }

    // ------------------------------------------------------------------
    // Player resolution
    // ------------------------------------------------------------------

    /**
     * Immutable result of a player name lookup.
     *
     * <p>Contains the player's UUID and display name. The {@code name}
     * field is the exact case-correct name from Bukkit (for online players)
     * or the input string (for offline players whose name casing cannot
     * be verified).</p>
     *
     * @param uuid the player's unique ID
     * @param name the player's name
     */
    public record ResolvedPlayer(UUID uuid, String name) {}

    /**
     * Resolves a player name to a UUID, including offline players who
     * previously joined the server.
     *
     * <p>Use this for commands that work with both online and offline
     * targets (e.g. placing a bounty, checking stats). For commands
     * that require the target to be online (e.g. paying coins), use
     * {@code Bukkit.getPlayer(name)} directly and null-check the result.</p>
     *
     * <p>Resolution order: online player first, then Paper's local
     * cache, then deprecated offline fallback. If the player cannot
     * be found (never joined the server), sends a red "player not found"
     * message to the sender and returns {@code null}.</p>
     *
     * <pre>{@code
     * ResolvedPlayer target = resolvePlayerByName(sender, args[0]);
     * if (target == null) return true;
     * // use target.uuid() and target.name()
     * }</pre>
     *
     * @param sender the command sender (receives error message on failure)
     * @param name   the player name to look up
     * @return a {@link ResolvedPlayer} with UUID and name, or {@code null}
     *         if the player was not found
     */
    @SuppressWarnings("deprecation") // getOfflinePlayer(String) — last-resort fallback
    protected ResolvedPlayer resolvePlayerByName(CommandSender sender, String name) {
        // 1. Online player — instant, exact match, correct casing
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return new ResolvedPlayer(online.getUniqueId(), online.getName());
        }

        // 2. Paper's local cache — no web request, no blocking
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null) {
            return new ResolvedPlayer(cached.getUniqueId(), name);
        }

        // 3. Last resort — may block if name is not in server's usercache.
        //    Safe for names that joined before (usercache hit). Only blocks
        //    for truly unknown names, which will fail the hasPlayedBefore check.
        OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
        if (offline.hasPlayedBefore() || offline.isOnline()) {
            return new ResolvedPlayer(offline.getUniqueId(), name);
        }

        sender.sendMessage(
            Component.text("Player not found: " + name, NamedTextColor.RED));
        return null;
    }

    // ------------------------------------------------------------------
    // Internal
    // ------------------------------------------------------------------

    private boolean checkPermission(CommandSender sender) {
        String permission = getRequiredPermission();
        return permission == null
               || permission.isEmpty()
               || sender.hasPermission(permission);
    }
}
