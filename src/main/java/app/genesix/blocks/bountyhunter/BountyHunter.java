package app.genesix.blocks.bountyhunter;

import app.genesix.blocks.blueprints.AbstractGenesixPlugin;

import java.sql.SQLException;

public final class BountyHunter extends AbstractGenesixPlugin {

    private BountyDatabase db;
    private BountyConfig config;
    private BountyManager manager;

    @Override
    protected void setup() {
        // Config
        config = new BountyConfig(this);
        config.load();

        // Database
        db = new BountyDatabase(this);
        try {
            db.initialize();
        } catch (SQLException e) {
            log().severe("Failed to initialize database: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // Economy: try Vault, fall back to SQLite
        EconomyProvider economy = tryLoadVault();
        if (economy == null) {
            log().info("Vault not found or no economy provider — using built-in coin system.");
            economy = new SqliteEconomyProvider(db);
        } else {
            log().info("Vault economy detected — using Vault.");
        }

        // Manager
        manager = new BountyManager(this, db, config, economy);

        // Commands
        BountyCommand bountyCommand = new BountyCommand(this, manager);
        getCommand("bounty").setExecutor(bountyCommand);
        getCommand("bounty").setTabCompleter(bountyCommand);

        // Listeners
        getServer().getPluginManager().registerEvents(new BountyKillListener(manager), this);
    }

    /**
     * Attempts to load VaultEconomyProvider via reflection-safe method.
     * VaultEconomyProvider is in its own file and only referenced here via its
     * static factory — the reference is conditional, preventing class-loading
     * issues when Vault is absent.
     */
    private EconomyProvider tryLoadVault() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return null;
        try {
            return VaultEconomyProvider.tryCreate(this);
        } catch (NoClassDefFoundError e) {
            log().warning("Vault classes not found despite plugin being present: " + e.getMessage());
            return null;
        }
    }

    @Override
    protected void teardown() {
        if (db != null) db.close();
    }
}
