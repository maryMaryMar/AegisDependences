package com.aegis.dependences;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Puente ligero hacia ItemsAdder con respaldo directo por componentes Paper 1.21+
 * (minecraft:custom_data -> itemsadder:{namespace,id}) para detección 100% infalible.
 */
public final class ItemsAdderBridge {

    private static final Set<String> NON_WEARABLE_BLOCKS = Set.of(
            "bed_head", "headstone", "shower_head", "fountain_head"
    );

    private static final Pattern IA_NS_ID_1 = Pattern.compile("itemsadder\\s*:\\s*\\{[^}]*id\\s*:\\s*\"([^\"]+)\"[^}]*namespace\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern IA_NS_ID_2 = Pattern.compile("itemsadder\\s*:\\s*\\{[^}]*namespace\\s*:\\s*\"([^\"]+)\"[^}]*id\\s*:\\s*\"([^\"]+)\"");

    private Method byItemStackMethod;
    private Method getInstanceMethod;
    private Method getNamespacedIdMethod;
    private Method getItemStackMethod;
    private boolean available;

    public ItemsAdderBridge() {
        initReflection();
    }

    public void initReflection() {
        try {
            Class<?> customStackClass = Class.forName("dev.lone.itemsadder.api.CustomStack");
            byItemStackMethod = customStackClass.getMethod("byItemStack", ItemStack.class);
            getInstanceMethod = customStackClass.getMethod("getInstance", String.class);
            getNamespacedIdMethod = customStackClass.getMethod("getNamespacedID");
            getItemStackMethod = customStackClass.getMethod("getItemStack");
            available = true;
        } catch (Throwable ignored) {
            available = false;
        }
    }

    public boolean isAvailable() {
        return available;
    }

    @Nullable
    public String getCustomId(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        if (!available) {
            initReflection();
        }
        if (available) {
            try {
                Object cs = byItemStackMethod.invoke(null, item);
                if (cs != null) {
                    Object id = getNamespacedIdMethod.invoke(cs);
                    if (id != null) {
                        return id.toString().toLowerCase(Locale.ROOT);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        // Respaldo directo leyendo minecraft:custom_data desde ItemMeta#getAsComponentString()
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            try {
                String comp = meta.getAsComponentString();
                if (comp != null && comp.contains("itemsadder")) {
                    Matcher m1 = IA_NS_ID_1.matcher(comp);
                    if (m1.find()) {
                        return (m1.group(2) + ":" + m1.group(1)).toLowerCase(Locale.ROOT);
                    }
                    Matcher m2 = IA_NS_ID_2.matcher(comp);
                    if (m2.find()) {
                        return (m2.group(1) + ":" + m2.group(2)).toLowerCase(Locale.ROOT);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    @Nullable
    public ItemStack buildItem(String namespacedId) {
        if (!available) {
            initReflection();
        }
        if (!available) {
            return null;
        }
        try {
            Object cs = getInstanceMethod.invoke(null, namespacedId);
            if (cs == null) {
                return null;
            }
            Object stack = getItemStackMethod.invoke(cs);
            return stack instanceof ItemStack is ? is : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    public CosmeticSlot classify(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        String id = getCustomId(item);
        if (id == null) {
            return null;
        }

        if (id.startsWith("asterea_elitras:")) {
            String slug = id.substring("asterea_elitras:".length());
            if ("forest_elytra".equals(slug)) {
                return null;
            }
            if (slug.endsWith("_3d")) {
                return CosmeticSlot.BACK;
            }
            if (item.getType() == Material.ELYTRA) {
                return CosmeticSlot.ELYTRA_WINGS;
            }
            return CosmeticSlot.BACK;
        }

        if (!id.startsWith("asterea_decor:")) {
            return null;
        }
        String slug = id.substring("asterea_decor:".length());
        for (String blocked : NON_WEARABLE_BLOCKS) {
            if (slug.contains(blocked)) {
                return null;
            }
        }

        if (containsAny(slug, "tail", "cola")) {
            return CosmeticSlot.TAIL;
        }
        if (containsAny(slug, "backpack", "bag", "quiver", "cape", "cloak", "wing", "scarf", "plushie")) {
            return CosmeticSlot.BACK;
        }
        if (containsAny(slug,
                "hat", "cap", "crown", "mask", "glasses", "halo", "horn", "headband",
                "ear", "hood", "antler", "costume", "plume", "hair", "wig", "beanie",
                "beret", "bowtie", "bandana", "monocle", "visor", "headphone", "airpod",
                "tiara", "goggle", "eyepatch", "blindfold", "aviator", "ribbon", "head")) {
            return CosmeticSlot.HEAD_HAT;
        }
        return null;
    }

    public ItemStack resolveWingDisplayItem(ItemStack chestplate, String customId) {
        if (customId.startsWith("asterea_elitras:") && !customId.endsWith("_3d")) {
            ItemStack item3d = buildItem(customId + "_3d");
            if (item3d != null && !item3d.getType().isAir()) {
                return item3d;
            }
        }
        ItemStack clone = chestplate.clone();
        clone.setAmount(1);
        return clone;
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) {
                return true;
            }
        }
        return false;
    }
}
