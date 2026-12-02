package com.aegis.dependences;

import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.Map;

/**
 * Intercepta clic derecho ANTES que ItemsAdder (LOWEST) y migra automáticamente cualquier cola/mochila/ala 3D
 * que entre en el slot de casco (por /hat o inventario) hacia el slot fijo al torso.
 */
public final class CosmeticListener implements Listener {

    private final AegisDependencesPlugin plugin;
    private final ItemsAdderBridge bridge;
    private final DisplayRigManager rigManager;

    public CosmeticListener(AegisDependencesPlugin plugin, ItemsAdderBridge bridge, DisplayRigManager rigManager) {
        this.plugin = plugin;
        this.bridge = bridge;
        this.rigManager = rigManager;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        EquipmentSlot hand = event.getHand();
        if (hand != EquipmentSlot.HAND && hand != EquipmentSlot.OFF_HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && !player.isSneaking()) {
            Block clicked = event.getClickedBlock();
            if (clicked != null && clicked.getType().isInteractable()) {
                return;
            }
        }

        ItemStack held = event.getItem();
        CosmeticSlot slot = bridge.classify(held);
        if (slot == null || slot == CosmeticSlot.ELYTRA_WINGS) {
            return;
        }

        event.setCancelled(true);
        event.setUseItemInHand(Event.Result.DENY);
        event.setUseInteractedBlock(Event.Result.DENY);
        PlayerInventory inv = player.getInventory();

        if (slot == CosmeticSlot.HEAD_HAT) {
            ItemStack single = held.clone();
            single.setAmount(1);
            ItemStack oldHelmet = inv.getHelmet();
            inv.setHelmet(single);
            consumeOneAndReturnOld(player, hand, held, oldHelmet);
            player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.7f, 1.15f);
            player.sendActionBar(Component.text("✔ Cosmético equipado en la cabeza", NamedTextColor.LIGHT_PURPLE));
            return;
        }

        ItemStack previous = rigManager.equipVirtual(player, slot, held);
        consumeOneAndReturnOld(player, hand, held, previous);
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.7f, 1.1f);
        String label = (slot == CosmeticSlot.TAIL) ? "Cola equipada (fija al torso)" : "Cosmético de espalda equipado";
        player.sendActionBar(Component.text("✔ " + label + " — /cosmeticos quitar", NamedTextColor.LIGHT_PURPLE));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onArmorChange(PlayerArmorChangeEvent event) {
        if (event.getSlotType() == PlayerArmorChangeEvent.SlotType.CHEST) {
            Bukkit.getScheduler().runTask(plugin, () -> rigManager.refreshPlayer(event.getPlayer()));
        } else if (event.getSlotType() == PlayerArmorChangeEvent.SlotType.HEAD) {
            Bukkit.getScheduler().runTask(plugin, () -> rigManager.migrateHelmetIfTorsoCosmetic(event.getPlayer()));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            rigManager.migrateHelmetIfTorsoCosmetic(event.getPlayer());
            rigManager.refreshPlayer(event.getPlayer());
        }, 5L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        rigManager.despawnPlayer(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> rigManager.refreshPlayer(event.getPlayer()));
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        rigManager.despawnPlayer(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> rigManager.refreshPlayer(event.getPlayer()), 2L);
    }

    private static void consumeOneAndReturnOld(Player player, EquipmentSlot hand, ItemStack held, ItemStack previous) {
        PlayerInventory inv = player.getInventory();
        if (held.getAmount() <= 1) {
            inv.setItem(hand, previous);
        } else {
            held.setAmount(held.getAmount() - 1);
            inv.setItem(hand, held);
            if (previous != null && !previous.getType().isAir()) {
                Map<Integer, ItemStack> overflow = inv.addItem(previous);
                for (ItemStack drop : overflow.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
            }
        }
    }
}
