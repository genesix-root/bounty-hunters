package app.genesix.blocks.blueprints.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.util.StringUtil;

/**
 * Command blueprint for {@code /root <subcommand>} style commands.
 *
 * <p>Maintains a registry of named subcommands (each a {@link BaseCommand})
 * and dispatches based on the first argument. Supports aliases so that
 * e.g. {@code /myplugin c} maps to the same handler as {@code /myplugin create}.</p>
 *
 * <p>Implements {@link TabCompleter} to suggest canonical subcommand names
 * (aliases are excluded from suggestions to avoid clutter). If a child
 * subcommand also implements {@link TabCompleter}, deeper completions are
 * delegated to it automatically.</p>
 *
 * <p>Dispatching to child commands uses the internal
 * {@link BaseCommand#dispatch} method rather than
 * {@link BaseCommand#onCommand}, avoiding passing {@code null} as the
 * {@link Command} parameter (which would violate the {@code @NotNull}
 * contract of {@link org.bukkit.command.CommandExecutor#onCommand}).</p>
 *
 * @since 1.0.0
 */
public abstract class SubcommandGroup extends BaseCommand implements TabCompleter {

    /**
     * Primary-name → handler map, in registration order (for stable help output).
     * Only canonical names are stored here; aliases are in {@link #aliasMap}.
     */
    private final Map<String, BaseCommand> primaryMap = new LinkedHashMap<>();

    /**
     * All names (canonical + aliases) → handler.
     * Used for O(1) dispatch lookup.
     */
    private final Map<String, BaseCommand> aliasMap = new HashMap<>();

    // ------------------------------------------------------------------
    // Registration
    // ------------------------------------------------------------------

    /**
     * Register a subcommand using its {@link BaseCommand#getName()} as the
     * primary key, with optional single-letter or shorthand aliases.
     *
     * <p>All names are lower-cased for case-insensitive lookup. The canonical
     * name is derived from {@code command.getName()} — do not pass it again
     * in {@code aliases}.</p>
     *
     * <p>Tab completion will only suggest the canonical name, not aliases,
     * to keep the suggestion list clean.</p>
     *
     * @param command the subcommand handler
     * @param aliases optional shorthand aliases (e.g. {@code "c"}, {@code "cr"})
     */
    protected void registerSubcommand(BaseCommand command, String... aliases) {
        String primary = command.getName().toLowerCase(java.util.Locale.ROOT);
        primaryMap.put(primary, command);
        aliasMap.put(primary, command);
        for (String alias : aliases) {
            aliasMap.put(alias.toLowerCase(java.util.Locale.ROOT), command);
        }
    }

    // ------------------------------------------------------------------
    // Dispatch (final)
    // ------------------------------------------------------------------

    /**
     * Dispatches to the matching subcommand. This method is final.
     *
     * <p>Flow:</p>
     * <ol>
     *   <li>No arguments → {@link #handleNoArgs}.</li>
     *   <li>{@code args[0]} not found in registry → {@link #handleUnknownSubcommand}.</li>
     *   <li>Found → subcommand permission is checked, then
     *       {@link BaseCommand#dispatch} is called with the remaining args
     *       and a composed label (e.g. {@code "myplugin create"}).</li>
     * </ol>
     *
     * <p><b>Note on permission checking:</b> Each subcommand's
     * {@link BaseCommand#dispatch} re-runs its own permission check. The
     * group-level permission (from {@link #getRequiredPermission}) is checked
     * first by {@link BaseCommand#dispatch} on this object before
     * {@link #execute} is even called.</p>
     */
    @Override
    protected final boolean execute(CommandSender sender, String label,
                                    String[] args) {
        if (args.length == 0) {
            return handleNoArgs(sender, label);
        }

        String subToken = args[0].toLowerCase(java.util.Locale.ROOT);
        BaseCommand sub = aliasMap.get(subToken);

        if (sub == null) {
            return handleUnknownSubcommand(sender, label, args[0]);
        }

        // Remaining args after stripping the subcommand token
        String[] remaining = new String[args.length - 1];
        System.arraycopy(args, 1, remaining, 0, remaining.length);

        // Composed label: "myplugin create" — shown in usage messages
        String composedLabel = label + " " + subToken;

        // Use dispatch() to avoid passing null as the @NotNull Command param
        return sub.dispatch(sender, composedLabel, remaining);
    }

    // ------------------------------------------------------------------
    // Tab completion
    // ------------------------------------------------------------------

    /**
     * Provides tab completion for subcommand names and delegates deeper
     * completion to child subcommands that implement {@link TabCompleter}.
     *
     * <p>Only canonical subcommand names (not aliases) are suggested to
     * keep the list clean and predictable for players.</p>
     *
     * <p>Suggestions are permission-filtered: subcommands the sender cannot
     * use are not shown.</p>
     */
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command,
                                       String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            // Suggest canonical subcommand names the sender has permission for
            List<String> available = new ArrayList<>();
            for (Map.Entry<String, BaseCommand> entry : primaryMap.entrySet()) {
                String perm = entry.getValue().getRequiredPermission();
                if (perm == null || perm.isEmpty() || sender.hasPermission(perm)) {
                    available.add(entry.getKey());
                }
            }
            StringUtil.copyPartialMatches(args[0], available, completions);
            Collections.sort(completions);
            return completions;
        }

        if (args.length > 1) {
            // Delegate deeper completion to the matching subcommand if it
            // implements TabCompleter
            BaseCommand sub = aliasMap.get(args[0].toLowerCase(java.util.Locale.ROOT));
            if (sub instanceof TabCompleter tc) {
                String perm = sub.getRequiredPermission();
                if (perm == null || perm.isEmpty() || sender.hasPermission(perm)) {
                    String[] subArgs = new String[args.length - 1];
                    System.arraycopy(args, 1, subArgs, 0, subArgs.length);
                    return tc.onTabComplete(sender, command, alias, subArgs);
                }
            }
        }

        return completions;
    }

    // ------------------------------------------------------------------
    // Extension points: agent may override
    // ------------------------------------------------------------------

    /**
     * Called when the command is invoked with no arguments.
     *
     * <p>Default shows a yellow usage hint and a list of available
     * subcommands (filtered by permission). Override to show a richer
     * help menu.</p>
     */
    protected boolean handleNoArgs(CommandSender sender, String label) {
        sender.sendMessage(
            Component.text("Usage: /" + label + " <subcommand>",
                           NamedTextColor.YELLOW));
        sender.sendMessage(
            Component.text("Available subcommands:", NamedTextColor.GRAY));

        for (Map.Entry<String, BaseCommand> entry : primaryMap.entrySet()) {
            String perm = entry.getValue().getRequiredPermission();
            if (perm == null || perm.isEmpty() || sender.hasPermission(perm)) {
                sender.sendMessage(
                    Component.text("  " + entry.getValue().getUsage()
                                   + " — " + entry.getValue().getDescription(),
                                   NamedTextColor.WHITE));
            }
        }
        return true;
    }

    /**
     * Called when the first argument does not match any registered subcommand.
     *
     * <p>Default sends a red "unknown subcommand" message with a usage hint.
     * Override to add fuzzy matching or a "did you mean?" suggestion.</p>
     *
     * @param sub the unrecognized subcommand token
     */
    protected boolean handleUnknownSubcommand(CommandSender sender,
                                              String label, String sub) {
        sender.sendMessage(
            Component.text("Unknown subcommand: ", NamedTextColor.RED)
                     .append(Component.text(sub, NamedTextColor.WHITE)));
        sender.sendMessage(
            Component.text("Run /" + label + " to see available subcommands.",
                           NamedTextColor.YELLOW));
        return true;
    }
}
