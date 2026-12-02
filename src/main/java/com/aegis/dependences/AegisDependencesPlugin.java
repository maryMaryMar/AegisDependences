package com.aegis.dependences;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class AegisDependencesPlugin extends JavaPlugin {

    private DisplayRigManager rigManager;

    @Override
    public void onEnable() {
        ItemsAdderBridge bridge = new ItemsAdderBridge();
        rigManager = new DisplayRigManager(this, bridge);
        rigManager.start();

        getServer().getPluginManager().registerEvents(new CosmeticListener(this, bridge, rigManager), this);

        PluginCommand cmd = getCommand("cosmeticos");
        if (cmd != null) {
            CosmeticsCommand executor = new CosmeticsCommand(rigManager);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        getLogger().info("AegisDependences habilitado (ItemsAdder=" + bridge.isAvailable() + ").");
    }

    @Override
    public void onDisable() {
        if (rigManager != null) {
            rigManager.stop();
        }
    }
}
