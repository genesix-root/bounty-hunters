package app.genesix.blocks.bountyhunter;

import app.genesix.blocks.blueprints.data.BaseConfigManager;
import net.kyori.adventure.text.Component;
import org.bukkit.plugin.Plugin;

public class BountyConfig extends BaseConfigManager {

    private static final String MIN_BOUNTY = "minimum-bounty-amount";
    private static final String MAX_BOUNTY = "maximum-bounty-amount";
    private static final String TAX_PCT = "bounty-tax-percentage";
    private static final String ALLOW_SELF = "allow-self-bounties";

    private static final String MSG_PREFIX = "messages.prefix";
    private static final String MSG_BOUNTY_SET = "messages.bounty-set";
    private static final String MSG_BOUNTY_SET_TAX = "messages.bounty-set-tax";
    private static final String MSG_BOUNTY_NOTIFIED = "messages.bounty-notified";
    private static final String MSG_BOUNTY_COLLECTED = "messages.bounty-collected";
    private static final String MSG_BOUNTY_BROADCAST = "messages.bounty-broadcast";
    private static final String MSG_NO_BOUNTY = "messages.no-bounty";
    private static final String MSG_BOUNTY_CHECK = "messages.bounty-check";
    private static final String MSG_BALANCE = "messages.balance";
    private static final String MSG_INSUFFICIENT = "messages.insufficient-funds";
    private static final String MSG_MIN_BOUNTY = "messages.min-bounty";
    private static final String MSG_MAX_BOUNTY = "messages.max-bounty";
    private static final String MSG_SELF_DENIED = "messages.self-bounty-denied";
    private static final String MSG_PLAYER_NOT_FOUND = "messages.player-not-found";
    private static final String MSG_TOP_HEADER = "messages.top-header";
    private static final String MSG_TOP_ENTRY = "messages.top-entry";
    private static final String MSG_TOP_EMPTY = "messages.top-empty";
    private static final String MSG_LIST_EMPTY = "messages.bounty-list-empty";
    private static final String MSG_NO_PERM = "messages.no-permission";
    private static final String MSG_MUST_PLAYER = "messages.must-be-player";
    private static final String MSG_INVALID_AMOUNT = "messages.invalid-amount";
    private static final String MSG_GUI_TITLE = "messages.gui-title";
    private static final String MSG_GUI_CLICK_INFO = "messages.gui-click-info";

    public BountyConfig(Plugin plugin) {
        super(plugin);
    }

    // ── Config getters ──────────────────────────────────────────────────────

    public int getMinBounty() { return getInt(MIN_BOUNTY, 100); }
    public int getMaxBounty() { return getInt(MAX_BOUNTY, 100000); }
    public double getTaxPercentage() { return getDouble(TAX_PCT, 0.0); }
    public boolean isAllowSelfBounties() { return getBoolean(ALLOW_SELF, false); }

    // ── Message helpers ─────────────────────────────────────────────────────

    public Component prefix() {
        return message(MSG_PREFIX, "<gray>[<gold>BountyHunter</gold>]</gray> ");
    }

    public Component msgBountySet(String target, long amount) {
        return message(MSG_BOUNTY_SET,
            "<green>Placed a bounty of <gold>{amount}</gold> coins on <white>{target}</white>!",
            "{target}", target, "{amount}", String.valueOf(amount));
    }

    public Component msgBountySetTax(String target, long amount, long tax) {
        return message(MSG_BOUNTY_SET_TAX,
            "<green>Placed bounty of <gold>{amount}</gold> coins on <white>{target}</white>. Tax: <red>{tax}</red> coins.",
            "{target}", target, "{amount}", String.valueOf(amount), "{tax}", String.valueOf(tax));
    }

    public Component msgBountyNotified(long amount, String placer) {
        return message(MSG_BOUNTY_NOTIFIED,
            "<yellow>A bounty of <gold>{amount}</gold> coins has been placed on you by <white>{placer}</white>!",
            "{amount}", String.valueOf(amount), "{placer}", placer);
    }

    public Component msgBountyCollected(long amount, String target) {
        return message(MSG_BOUNTY_COLLECTED,
            "<green>You collected a bounty of <gold>{amount}</gold> coins by killing <white>{target}</white>!",
            "{amount}", String.valueOf(amount), "{target}", target);
    }

    public Component msgBountyBroadcast(String killer, String target, long amount) {
        return message(MSG_BOUNTY_BROADCAST,
            "<gold><bold>BOUNTY CLAIMED!</bold></gold> <white>{killer}</white> <gray>eliminated</gray> <white>{target}</white> <gray>and claimed</gray> <gold>{amount}</gold> <gray>coins!",
            "{killer}", killer, "{target}", target, "{amount}", String.valueOf(amount));
    }

    public Component msgNoBounty(String target) {
        return message(MSG_NO_BOUNTY, "<yellow>{target} has no active bounty.", "{target}", target);
    }

    public Component msgBountyCheck(String target, long amount) {
        return message(MSG_BOUNTY_CHECK,
            "<yellow>{target} has a bounty of <gold>{amount}</gold> coins.",
            "{target}", target, "{amount}", String.valueOf(amount));
    }

    public Component msgBalance(long balance) {
        return message(MSG_BALANCE, "<yellow>Your balance: <gold>{balance}</gold> coins.", "{balance}", String.valueOf(balance));
    }

    public Component msgInsufficientFunds(long needed, long have) {
        return message(MSG_INSUFFICIENT,
            "<red>Insufficient funds. You need <gold>{amount}</gold> coins but have <gold>{balance}</gold>.",
            "{amount}", String.valueOf(needed), "{balance}", String.valueOf(have));
    }

    public Component msgMinBounty(int min) {
        return message(MSG_MIN_BOUNTY, "<red>Minimum bounty is <gold>{min}</gold> coins.", "{min}", String.valueOf(min));
    }

    public Component msgMaxBounty(int max) {
        return message(MSG_MAX_BOUNTY, "<red>Maximum bounty is <gold>{max}</gold> coins.", "{max}", String.valueOf(max));
    }

    public Component msgSelfDenied() {
        return message(MSG_SELF_DENIED, "<red>You cannot place a bounty on yourself.");
    }

    public Component msgPlayerNotFound(String player) {
        return message(MSG_PLAYER_NOT_FOUND, "<red>Player <white>{player}</white> not found.", "{player}", player);
    }

    public Component msgTopHeader() {
        return message(MSG_TOP_HEADER, "<gold><bold>Top Bounty Hunters:</bold></gold>");
    }

    public Component msgTopEntry(int rank, String hunter, long amount) {
        return message(MSG_TOP_ENTRY,
            "<gray>{rank}. <white>{hunter}</white> - <gold>{amount}</gold> coins collected",
            "{rank}", String.valueOf(rank), "{hunter}", hunter, "{amount}", String.valueOf(amount));
    }

    public Component msgTopEmpty() {
        return message(MSG_TOP_EMPTY, "<yellow>No bounty hunters yet.");
    }

    public Component msgListEmpty() {
        return message(MSG_LIST_EMPTY, "<yellow>There are no active bounties.");
    }

    public Component msgNoPermission() {
        return message(MSG_NO_PERM, "<red>You don't have permission to use this command.");
    }

    public Component msgMustBePlayer() {
        return message(MSG_MUST_PLAYER, "<red>This command can only be used by players.");
    }

    public Component msgInvalidAmount() {
        return message(MSG_INVALID_AMOUNT, "<red>Invalid amount. Please enter a positive number.");
    }

    public String getGuiTitle() {
        return getString(MSG_GUI_TITLE, "Active Bounties");
    }

    public Component msgGuiClickInfo(String target, long amount, int count) {
        return message(MSG_GUI_CLICK_INFO,
            "<yellow>{target}: <gold>{amount}</gold> coins | <gray>{count} placer(s)",
            "{target}", target, "{amount}", String.valueOf(amount), "{count}", String.valueOf(count));
    }
}
