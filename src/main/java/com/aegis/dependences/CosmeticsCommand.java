package com.aegis.dependences;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CosmeticsCommand implements CommandExecutor, TabCompleter {

    private final DisplayRigManager rigManager;

    public CosmeticsCommand(DisplayRigManager rigManager) {
        this.rigManager = rigManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("aegisdependences.admin")) {
                sender.sendMessage(Component.text("No tienes permiso para recargar AegisDependences.", NamedTextColor.RED));
                return true;
            }
            rigManager.reload();
            sender.sendMessage(Component.text("✔ AegisDependences recargado correctamente.", NamedTextColor.GREEN));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Solo los jugadores pueden gestionar sus cosméticos.", NamedTextColor.RED));
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("ver")) {
            DisplayRigManager.EquippedState st = rigManager.getState(player.getUniqueId());
            String back = st.backItem != null ? st.backItem.getType().name() : "Ninguno";
            String tail = st.tailItem != null ? st.tailItem.getType().name() : "Ninguna";
            player.sendMessage(Component.text("✦ Cosméticos fijos al torso:", NamedTextColor.LIGHT_PURPLE));
            player.sendMessage(Component.text("  • Espalda: " + back, NamedTextColor.GRAY));
            player.sendMessage(Component.text("  • Cola: " + tail, NamedTextColor.GRAY));
            player.sendMessage(Component.text("  Usa /cosmeticos quitar [espalda|cola|todos]", NamedTextColor.DARK_GRAY));
            return true;
        }

        if (args[0].equalsIgnoreCase("quitar") || args[0].equalsIgnoreCase("remove")) {
            String target = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "todos";
            int removed = 0;
            if (target.equals("espalda") || target.equals("back") || target.equals("todos") || target.equals("all")) {
                ItemStack back = rigManager.unequipVirtual(player, CosmeticSlot.BACK);
                if (back != null) {
                    giveOrDrop(player, back);
                    removed++;
                }
            }
            if (target.equals("cola") || target.equals("tail") || target.equals("todos") || target.equals("all")) {
                ItemStack tail = rigManager.unequipVirtual(player, CosmeticSlot.TAIL);
                if (tail != null) {
                    giveOrDrop(player, tail);
                    removed++;
                }
            }
            if (removed > 0) {
                player.sendMessage(Component.text("✔ Cosmético(s) devuelto(s) a tu inventario.", NamedTextColor.GREEN));
            } else {
                player.sendMessage(Component.text("No tienes ningún cosmético equipado en ese slot.", NamedTextColor.YELLOW));
            }
            return true;
        }

        player.sendMessage(Component.text("Uso: /cosmeticos [ver | quitar [espalda|cola|todos]]", NamedTextColor.YELLOW));
        return true;
    }

    private static void giveOrDrop(Player player, ItemStack item) {
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(item);
        for (ItemStack drop : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            return sender.hasPermission("aegisdependences.admin")
                    ? List.of("ver", "quitar", "reload")
                    : List.of("ver", "quitar");
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("quitar") || args[0].equalsIgnoreCase("remove"))) {
            return List.of("todos", "espalda", "cola");
        }
        return List.of();
    }
}
