package com.aegis.dependences;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.Nullable;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Gestiona entidades ItemDisplay sincronizadas exclusivamente al torso (bodyYaw) del jugador.
 * Garantiza que alas 3D, colas y mochilas nunca roten con la mirada (pitch/head yaw) del jugador.
 */
public final class DisplayRigManager {

    private final AegisDependencesPlugin plugin;
    private final ItemsAdderBridge bridge;
    private final File dataFile;

    private final Map<UUID, EquippedState> equipped = new HashMap<>();
    private final Map<UUID, ActiveEntities> activeEntities = new HashMap<>();
    private BukkitTask tickTask;
    private long tickCounter;

    public DisplayRigManager(AegisDependencesPlugin plugin, ItemsAdderBridge bridge) {
        this.plugin = plugin;
        this.bridge = bridge;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
    }

    public void start() {
        loadAll();
        for (Player p : Bukkit.getOnlinePlayers()) {
            refreshPlayer(p);
        }
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        saveAll();
        for (ActiveEntities ae : activeEntities.values()) {
            ae.despawnAll();
        }
        activeEntities.clear();
    }

    public void reload() {
        for (ActiveEntities ae : activeEntities.values()) {
            ae.despawnAll();
        }
        activeEntities.clear();
        loadAll();
        for (Player p : Bukkit.getOnlinePlayers()) {
            refreshPlayer(p);
        }
    }

    public EquippedState getState(UUID uuid) {
        return equipped.computeIfAbsent(uuid, k -> new EquippedState());
    }

    @Nullable
    public ItemStack equipVirtual(Player player, CosmeticSlot slot, ItemStack newItem) {
        if (slot != CosmeticSlot.BACK && slot != CosmeticSlot.TAIL) {
            return null;
        }
        ItemStack single = newItem.clone();
        single.setAmount(1);
        EquippedState st = getState(player.getUniqueId());
        ItemStack previous = (slot == CosmeticSlot.BACK) ? st.backItem : st.tailItem;
        if (slot == CosmeticSlot.BACK) {
            st.backItem = single;
        } else {
            st.tailItem = single;
        }
        saveAll();
        refreshPlayer(player);
        return previous;
    }

    @Nullable
    public ItemStack unequipVirtual(Player player, CosmeticSlot slot) {
        EquippedState st = equipped.get(player.getUniqueId());
        if (st == null) {
            return null;
        }
        ItemStack prev = null;
        if (slot == CosmeticSlot.BACK && st.backItem != null) {
            prev = st.backItem;
            st.backItem = null;
        } else if (slot == CosmeticSlot.TAIL && st.tailItem != null) {
            prev = st.tailItem;
            st.tailItem = null;
        }
        if (prev != null) {
            saveAll();
            refreshPlayer(player);
        }
        return prev;
    }

    public void refreshPlayer(Player player) {
        if (!player.isOnline()) {
            despawnPlayer(player.getUniqueId());
            return;
        }
        if (!isVisible(player)) {
            ActiveEntities ae = activeEntities.get(player.getUniqueId());
            if (ae != null) {
                ae.despawnAll();
            }
            return;
        }

        EquippedState st = equipped.get(player.getUniqueId());
        ItemStack chest = player.getInventory().getChestplate();
        ItemStack wingDisplayItem = null;
        if (chest != null && bridge.classify(chest) == CosmeticSlot.ELYTRA_WINGS) {
            String cid = bridge.getCustomId(chest);
            if (cid != null) {
                wingDisplayItem = bridge.resolveWingDisplayItem(chest, cid);
            }
        }

        ItemStack backItem = (st != null) ? st.backItem : null;
        ItemStack tailItem = (st != null) ? st.tailItem : null;

        if (wingDisplayItem == null && backItem == null && tailItem == null) {
            despawnPlayer(player.getUniqueId());
            return;
        }

        ActiveEntities ae = activeEntities.computeIfAbsent(player.getUniqueId(), k -> new ActiveEntities());
        ae.wings = syncSlot(player, ae.wings, wingDisplayItem);
        ae.back = syncSlot(player, ae.back, backItem);
        ae.tail = syncSlot(player, ae.tail, tailItem);
    }

    public void despawnPlayer(UUID uuid) {
        ActiveEntities ae = activeEntities.remove(uuid);
        if (ae != null) {
            ae.despawnAll();
        }
    }

    private void tickAll() {
        tickCounter++;
        for (Player player : Bukkit.getOnlinePlayers()) {
            ActiveEntities ae = activeEntities.get(player.getUniqueId());
            if (ae == null) {
                // Comprobar si lleva elitra puesta por primera vez (ej. /ia o plugin externo)
                ItemStack chest = player.getInventory().getChestplate();
                if (chest != null && !chest.getType().isAir() && bridge.classify(chest) == CosmeticSlot.ELYTRA_WINGS) {
                    refreshPlayer(player);
                }
                continue;
            }
            if (!isVisible(player)) {
                ae.despawnAll();
                continue;
            }
            // Verificar consistencia de elitra en pecho cada 5 ticks
            if ((tickCounter % 5L) == 0L) {
                ItemStack chest = player.getInventory().getChestplate();
                boolean shouldHaveWings = chest != null && bridge.classify(chest) == CosmeticSlot.ELYTRA_WINGS;
                if (shouldHaveWings != (ae.wings != null && ae.wings.isValid())) {
                    refreshPlayer(player);
                    ae = activeEntities.get(player.getUniqueId());
                    if (ae == null) {
                        continue;
                    }
                }
            }

            float bodyYaw = player.getBodyYaw();
            boolean sneaking = player.isSneaking();
            boolean gliding = player.isGliding();
            double yPivot = sneaking ? 1.24 : 1.52;
            if (gliding) {
                yPivot = 0.65;
            } else if (player.isSwimming()) {
                yPivot = 0.55;
            }

            Location baseLoc = player.getLocation();
            Location target = new Location(baseLoc.getWorld(), baseLoc.getX(), baseLoc.getY() + yPivot, baseLoc.getZ(), bodyYaw, 0f);

            if (ae.wings != null && ae.wings.isValid()) {
                if (ae.wings.getWorld() != target.getWorld()) {
                    refreshPlayer(player);
                } else {
                    float glideTilt = gliding ? (float) Math.toRadians(68.0) : (float) Math.toRadians(Math.sin(tickCounter * 0.14) * 1.6);
                    ae.wings.setRotation(bodyYaw, 0f);
                    ae.wings.teleport(target);
                    ae.wings.setTransformation(new Transformation(
                            new Vector3f(0f, gliding ? -0.10f : 0f, gliding ? -0.15f : 0f),
                            new AxisAngle4f(glideTilt, 1f, 0f, 0f),
                            new Vector3f(1f, 1f, 1f),
                            new AxisAngle4f(0f, 0f, 1f, 0f)
                    ));
                }
            }

            if (ae.back != null && ae.back.isValid()) {
                if (ae.back.getWorld() != target.getWorld()) {
                    refreshPlayer(player);
                } else {
                    float sway = (float) Math.toRadians(Math.sin(tickCounter * 0.12) * 1.2);
                    ae.back.setRotation(bodyYaw, 0f);
                    ae.back.teleport(target);
                    ae.back.setTransformation(new Transformation(
                            new Vector3f(0f, 0f, 0f),
                            new AxisAngle4f(sway, 1f, 0f, 0f),
                            new Vector3f(1f, 1f, 1f),
                            new AxisAngle4f(0f, 0f, 1f, 0f)
                    ));
                }
            }

            if (ae.tail != null && ae.tail.isValid()) {
                if (ae.tail.getWorld() != target.getWorld()) {
                    refreshPlayer(player);
                } else {
                    boolean moving = player.getVelocity().lengthSquared() > 0.002 || player.isSprinting();
                    double speed = moving ? 0.30 : 0.10;
                    float amp = moving ? 6.5f : 2.2f;
                    float wag = (float) Math.toRadians(Math.sin(tickCounter * speed) * amp);
                    ae.tail.setRotation(bodyYaw, 0f);
                    ae.tail.teleport(target);
                    ae.tail.setTransformation(new Transformation(
                            new Vector3f(0f, 0f, 0f),
                            new AxisAngle4f(wag, 0f, 1f, 0f),
                            new Vector3f(1f, 1f, 1f),
                            new AxisAngle4f(0f, 0f, 0f, 1f)
                    ));
                }
            }
        }
    }

    @Nullable
    private ItemDisplay syncSlot(Player player, @Nullable ItemDisplay current, @Nullable ItemStack item) {
        if (item == null || item.getType().isAir()) {
            if (current != null && current.isValid()) {
                current.remove();
            }
            return null;
        }
        if (current != null && current.isValid() && current.getWorld() == player.getWorld()) {
            current.setItemStack(item);
            return current;
        }
        if (current != null) {
            current.remove();
        }
        Location spawnLoc = player.getLocation().add(0, 1.52, 0);
        spawnLoc.setYaw(player.getBodyYaw());
        spawnLoc.setPitch(0f);
        return player.getWorld().spawn(spawnLoc, ItemDisplay.class, display -> {
            display.setItemStack(item);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.HEAD);
            display.setBillboard(Display.Billboard.FIXED);
            display.setTeleportDuration(1);
            display.setInterpolationDuration(1);
            display.setInterpolationDelay(0);
            display.setPersistent(false);
            display.setViewRange(0.85f);
            display.setShadowRadius(0f);
            display.setShadowStrength(0f);
        });
    }

    private static boolean isVisible(Player player) {
        if (!player.isValid() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR || player.isInvisible()) {
            return false;
        }
        for (MetadataValue mv : player.getMetadata("vanished")) {
            if (mv.asBoolean()) {
                return false;
            }
        }
        return true;
    }

    public void loadAll() {
        equipped.clear();
        if (!dataFile.exists()) {
            return;
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection playersSec = yml.getConfigurationSection("players");
        if (playersSec == null) {
            return;
        }
        for (String key : playersSec.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                ConfigurationSection ps = playersSec.getConfigurationSection(key);
                if (ps == null) continue;
                EquippedState st = new EquippedState();
                st.backItem = ps.getItemStack("back");
                st.tailItem = ps.getItemStack("tail");
                if (st.backItem != null || st.tailItem != null) {
                    equipped.put(uuid, st);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void saveAll() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, EquippedState> entry : equipped.entrySet()) {
            EquippedState st = entry.getValue();
            if (st.backItem == null && st.tailItem == null) {
                continue;
            }
            String base = "players." + entry.getKey();
            if (st.backItem != null) {
                yml.set(base + ".back", st.backItem);
            }
            if (st.tailItem != null) {
                yml.set(base + ".tail", st.tailItem);
            }
        }
        try {
            yml.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar data.yml: " + e.getMessage());
        }
    }

    public static final class EquippedState {
        public @Nullable ItemStack backItem;
        public @Nullable ItemStack tailItem;
    }

    private static final class ActiveEntities {
        @Nullable ItemDisplay wings;
        @Nullable ItemDisplay back;
        @Nullable ItemDisplay tail;

        void despawnAll() {
            if (wings != null) {
                wings.remove();
                wings = null;
            }
            if (back != null) {
                back.remove();
                back = null;
            }
            if (tail != null) {
                tail.remove();
                tail = null;
            }
        }
    }
}
