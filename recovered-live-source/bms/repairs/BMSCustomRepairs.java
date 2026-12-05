/*
 * Decompiled with CFR 0.152.
 */
package bms.repairs;

import dev.lone.itemsadder.api.CustomStack;
import io.lumine.mythic.api.volatilecode.handlers.VolatileItemHandler;
import io.lumine.mythic.bukkit.MythicBukkit;
import java.lang.invoke.CallSite;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import xyz.alexcrea.cuanvil.api.event.listener.CAClickResultBypassEvent;
import xyz.alexcrea.cuanvil.api.event.listener.CAEarlyPreAnvilBypassEvent;

public final class BMSCustomRepairs
extends JavaPlugin
implements Listener,
CommandExecutor {
    private Object mythic;
    private Method mythicId;
    private Method mythicItem;
    private Method mythicNames;
    private final Map<UUID, Long> notices = new HashMap<UUID, Long>();

    public void onEnable() {
        this.saveDefaultConfig();
        this.getCommand("bmsrepairadmin").setExecutor((CommandExecutor)this);
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)this);
        try {
            Plugin plugin = Bukkit.getPluginManager().getPlugin("MythicMobs");
            this.mythic = plugin.getClass().getMethod("getItemManager", new Class[0]).invoke((Object)plugin, new Object[0]);
            this.mythicId = this.mythic.getClass().getMethod("getMythicTypeFromItem", ItemStack.class);
            this.mythicItem = this.mythic.getClass().getMethod("getItemStack", String.class);
            this.mythicNames = this.mythic.getClass().getMethod("getItemNames", new Class[0]);
        }
        catch (Exception exception) {
            throw new IllegalStateException("Mythic item identity unavailable", exception);
        }
        this.getLogger().info("Enabled repair engine 1.0.2: component-safe native/ItemsAdder/Crucible durability; exact CustomAnvil kit identities.");
    }

    private String ia(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType().isAir()) {
            return null;
        }
        CustomStack customStack = CustomStack.byItemStack((ItemStack)itemStack);
        return customStack == null ? null : customStack.getNamespacedID();
    }

    private String mm(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType().isAir()) {
            return null;
        }
        try {
            return (String)this.mythicId.invoke(this.mythic, itemStack);
        }
        catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private boolean customMm(ItemStack itemStack) {
        return itemStack != null && MythicBukkit.inst().getItemManager().hasCustomDurability(itemStack);
    }

    private ItemStack remainingMm(ItemStack itemStack, int n) {
        ItemStack itemStack2 = itemStack.clone();
        VolatileItemHandler volatileItemHandler = MythicBukkit.inst().getVolatileCodeHandler().getItemHandler();
        itemStack2 = volatileItemHandler.setNBTData(itemStack2, volatileItemHandler.getNBTData(itemStack2).createBuilder().putInt("MYTHIC_CURRENT_CUSTOM_DURABILITY", n).build());
        Damageable damageable = (Damageable)itemStack2.getItemMeta();
        damageable.setDamage(n >= this.max(itemStack2) ? 0 : Math.max(1, (this.max(itemStack2) - n) * Math.max(1, itemStack2.getType().getMaxDurability()) / this.max(itemStack2)));
        itemStack2.setItemMeta((ItemMeta)damageable);
        return itemStack2;
    }

    private int max(ItemStack itemStack) {
        ItemMeta itemMeta;
        if (itemStack == null || !((itemMeta = itemStack.getItemMeta()) instanceof Damageable)) {
            return 0;
        }
        Damageable damageable = (Damageable)itemMeta;
        itemMeta = CustomStack.byItemStack((ItemStack)itemStack);
        if (itemMeta != null && itemMeta.hasCustomDurability()) {
            return itemMeta.getMaxDurability();
        }
        if (this.customMm(itemStack)) {
            return MythicBukkit.inst().getItemManager().getMaxCustomDurability(itemStack);
        }
        return damageable.hasMaxDamage() ? damageable.getMaxDamage() : (int)itemStack.getType().getMaxDurability();
    }

    private int damage(ItemStack itemStack) {
        ItemMeta itemMeta;
        if (itemStack == null || !((itemMeta = itemStack.getItemMeta()) instanceof Damageable)) {
            return 0;
        }
        Damageable damageable = (Damageable)itemMeta;
        itemMeta = CustomStack.byItemStack((ItemStack)itemStack);
        if (itemMeta != null && itemMeta.hasCustomDurability()) {
            return Math.max(0, itemMeta.getMaxDurability() - itemMeta.getDurability());
        }
        if (this.customMm(itemStack)) {
            return Math.max(0, this.max(itemStack) - MythicBukkit.inst().getItemManager().getCurrentCustomDurability(itemStack));
        }
        return damageable.getDamage();
    }

    private boolean armor(ItemStack itemStack) {
        String string = itemStack.getType().name();
        return string.endsWith("_HELMET") || string.endsWith("_CHESTPLATE") || string.endsWith("_LEGGINGS") || string.endsWith("_BOOTS") || string.equals("ELYTRA");
    }

    private String profile(ItemStack itemStack) {
        if (this.max(itemStack) <= 0) {
            return null;
        }
        String string = this.mm(itemStack);
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("class-weapons");
        if (string != null && configurationSection != null && configurationSection.isString(string)) {
            return configurationSection.getString(string);
        }
        String string2 = this.ia(itemStack);
        if (string2 != null) {
            String string3 = string2.split(":", 2)[0];
            if (string3.startsWith("bms_ac_") && this.getConfig().getConfigurationSection("kit-names").contains(string3.substring(7))) {
                return string3.substring(7);
            }
            if (string3.equals(this.getConfig().getString("mineral-namespace"))) {
                return this.armor(itemStack) ? "mineral_armor" : "mineral_tools";
            }
            if (this.getConfig().getStringList("crate-namespaces").contains(string3)) {
                return this.armor(itemStack) ? "crate_armor" : "crate_tools";
            }
            return "artisan";
        }
        return string == null ? null : "artisan";
    }

    private boolean kit(ItemStack itemStack) {
        String string = this.ia(itemStack);
        return string != null && string.startsWith(this.getConfig().getString("kit-namespace") + ":");
    }

    private boolean accepts(ItemStack itemStack, ItemStack itemStack2) {
        String string = this.profile(itemStack);
        return string != null && Objects.equals(this.ia(itemStack2), this.getConfig().getString("kit-namespace") + ":" + string);
    }

    private ItemStack restored(ItemStack itemStack) {
        if (this.customMm(itemStack)) {
            return this.remainingMm(itemStack, this.max(itemStack));
        }
        ItemStack itemStack2 = itemStack.clone();
        Damageable damageable = (Damageable)itemStack2.getItemMeta();
        damageable.setDamage(0);
        itemStack2.setItemMeta((ItemMeta)damageable);
        return itemStack2;
    }

    private void present(PrepareAnvilEvent prepareAnvilEvent) {
        ItemStack itemStack = prepareAnvilEvent.getInventory().getItem(0);
        ItemStack itemStack2 = prepareAnvilEvent.getInventory().getItem(1);
        String string = this.profile(itemStack);
        if (this.kit(itemStack2)) {
            if (string != null && this.accepts(itemStack, itemStack2) && itemStack.getAmount() == 1 && this.damage(itemStack) > 0) {
                prepareAnvilEvent.setResult(this.restored(itemStack));
                prepareAnvilEvent.getView().setMaximumRepairCost(1000);
                prepareAnvilEvent.getView().setRepairItemCountCost(1);
                prepareAnvilEvent.getView().setRepairCost(this.getConfig().getInt("xp-levels", 5));
            } else {
                prepareAnvilEvent.setResult(null);
            }
            return;
        }
        if (string != null && prepareAnvilEvent.getResult() != null && this.damage(prepareAnvilEvent.getResult()) < this.damage(itemStack)) {
            prepareAnvilEvent.setResult(null);
        }
    }

    @EventHandler
    public void early(CAEarlyPreAnvilBypassEvent cAEarlyPreAnvilBypassEvent) {
        if (this.kit(cAEarlyPreAnvilBypassEvent.getEvent().getInventory().getItem(1))) {
            cAEarlyPreAnvilBypassEvent.setCancelled(true);
            this.present(cAEarlyPreAnvilBypassEvent.getEvent());
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void prepare(PrepareAnvilEvent prepareAnvilEvent) {
        this.present(prepareAnvilEvent);
    }

    @EventHandler
    public void bypass(CAClickResultBypassEvent cAClickResultBypassEvent) {
        if (this.kit(cAClickResultBypassEvent.getEvent().getView().getTopInventory().getItem(1))) {
            cAClickResultBypassEvent.setCancelled(true);
        }
    }

    private void notice(Player player, String string) {
        long l = System.currentTimeMillis();
        if (l - this.notices.getOrDefault(player.getUniqueId(), 0L) > 1000L) {
            player.sendMessage(string);
            this.notices.put(player.getUniqueId(), l);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent inventoryClickEvent) {
        AnvilView anvilView;
        InventoryView inventoryView;
        block14: {
            block13: {
                inventoryView = inventoryClickEvent.getView();
                if (!(inventoryView instanceof AnvilView)) break block13;
                anvilView = (AnvilView)inventoryView;
                if (inventoryClickEvent.getRawSlot() == 2 && (inventoryView = inventoryClickEvent.getWhoClicked()) instanceof Player) break block14;
            }
            return;
        }
        Player player = (Player)inventoryView;
        inventoryView = anvilView.getTopInventory().getItem(0);
        ItemStack itemStack = anvilView.getTopInventory().getItem(1);
        String string = this.profile((ItemStack)inventoryView);
        if (!this.kit(itemStack)) {
            if (string != null && inventoryClickEvent.getCurrentItem() != null && this.damage(inventoryClickEvent.getCurrentItem()) < this.damage((ItemStack)inventoryView)) {
                inventoryClickEvent.setCancelled(true);
                this.notice(player, "\u00a7cThis custom equipment needs a forged restoration kit.");
            }
            return;
        }
        inventoryClickEvent.setCancelled(true);
        if (string == null || !this.accepts((ItemStack)inventoryView, itemStack) || this.damage((ItemStack)inventoryView) <= 0 || inventoryView.getAmount() != 1) {
            this.notice(player, "\u00a7cUse damaged custom equipment and its matching restoration kit.");
            return;
        }
        if (inventoryClickEvent.getClick() != ClickType.LEFT && inventoryClickEvent.getClick() != ClickType.RIGHT && inventoryClickEvent.getClick() != ClickType.SHIFT_LEFT && inventoryClickEvent.getClick() != ClickType.SHIFT_RIGHT) {
            return;
        }
        boolean bl = inventoryClickEvent.isShiftClick();
        ItemStack itemStack2 = player.getItemOnCursor();
        if (bl ? player.getInventory().firstEmpty() < 0 : itemStack2 != null && !itemStack2.getType().isAir()) {
            this.notice(player, "\u00a7cMake room before taking the repaired item.");
            return;
        }
        int n = this.getConfig().getInt("xp-levels", 5);
        if (player.getLevel() < n) {
            this.notice(player, "\u00a7cYou need " + n + " XP levels for this repair.");
            return;
        }
        ItemStack itemStack3 = this.restored((ItemStack)inventoryView);
        int n2 = this.damage((ItemStack)inventoryView);
        anvilView.getTopInventory().setItem(2, null);
        anvilView.getTopInventory().setItem(0, null);
        if (itemStack.getAmount() == 1) {
            anvilView.getTopInventory().setItem(1, null);
        } else {
            ItemStack itemStack4 = itemStack.clone();
            itemStack4.setAmount(itemStack.getAmount() - 1);
            anvilView.getTopInventory().setItem(1, itemStack4);
        }
        player.giveExpLevels(-n);
        if (bl) {
            player.getInventory().addItem(new ItemStack[]{itemStack3});
        } else {
            player.setItemOnCursor(itemStack3);
        }
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 1.0f, 1.0f);
        player.sendMessage("\u00a7aEquipment fully restored. \u00a77Consumed 1 restoration kit and " + n + " XP levels.");
        this.getLogger().info("REPAIR player=" + String.valueOf(player.getUniqueId()) + " profile=" + string + " restored=" + n2 + " kit=1 xp=" + n);
        player.saveData();
    }

    private void check(boolean bl, String string) {
        if (!bl) {
            throw new IllegalStateException(string);
        }
    }

    private ItemStack damaged(ItemStack itemStack) {
        if (this.customMm(itemStack)) {
            return this.remainingMm(itemStack, Math.max(1, this.max(itemStack) / 3));
        }
        ItemStack itemStack2 = itemStack.clone();
        Damageable damageable = (Damageable)itemStack2.getItemMeta();
        damageable.setDamage(Math.max(1, this.max(itemStack) / 2));
        itemStack2.setItemMeta((ItemMeta)damageable);
        return itemStack2;
    }

    private void testStack(ItemStack itemStack, String string, List<String> list) {
        String string2 = this.profile(itemStack);
        if (string2 == null) {
            return;
        }
        CustomStack customStack = CustomStack.getInstance((String)("bms_repair:" + string2));
        this.check(customStack != null, "Missing kit for " + string + " / " + string2);
        ItemStack itemStack2 = this.damaged(itemStack);
        ItemStack itemStack3 = itemStack2.clone();
        ItemStack itemStack4 = this.restored(itemStack2);
        this.check(this.damage(itemStack2) > 0, "Could not damage test item " + string);
        this.check(this.damage(itemStack4) == 0, "Repair did not restore " + string);
        this.check(itemStack2.equals((Object)itemStack3), "Repair mutated input " + string);
        this.check(this.accepts(itemStack2, customStack.getItemStack()), "Correct kit refused " + string);
        this.check(!this.accepts(itemStack2, new ItemStack(customStack.getItemStack().getType())), "Plain material spoof accepted " + string);
        this.check(Objects.equals(this.ia(itemStack2), this.ia(itemStack4)) && Objects.equals(this.mm(itemStack2), this.mm(itemStack4)), "Custom identity changed " + string);
        this.check(itemStack.getEnchantments().equals(itemStack4.getEnchantments()), "Enchantments changed " + string);
        this.check(itemStack.getItemMeta().getAttributeModifiers() == null ? itemStack4.getItemMeta().getAttributeModifiers() == null : itemStack.getItemMeta().getAttributeModifiers().equals((Object)itemStack4.getItemMeta().getAttributeModifiers()), "Attributes changed " + string);
        this.check(Objects.equals(itemStack.getItemMeta().itemName(), itemStack4.getItemMeta().itemName()), "Item name changed " + string);
        this.check(Objects.equals(itemStack.getItemMeta().displayName(), itemStack4.getItemMeta().displayName()), "Display name changed " + string);
        this.check(Objects.equals(itemStack.getItemMeta().lore(), itemStack4.getItemMeta().lore()), "Lore changed " + string);
        ItemStack itemStack5 = this.restored(itemStack);
        this.check(itemStack5.isSimilar(itemStack4), "Other item components changed " + string);
        list.add(string + " -> " + string2 + " PASS max=" + this.max(itemStack));
    }

    private static Object blank(Class<?> clazz) {
        if (!clazz.isPrimitive()) {
            return null;
        }
        if (clazz == Boolean.TYPE) {
            return false;
        }
        if (clazz == Integer.TYPE) {
            return 0;
        }
        if (clazz == Long.TYPE) {
            return 0L;
        }
        if (clazz == Float.TYPE) {
            return Float.valueOf(0.0f);
        }
        if (clazz == Double.TYPE) {
            return 0.0;
        }
        if (clazz == Short.TYPE) {
            return (short)0;
        }
        if (clazz == Byte.TYPE) {
            return (byte)0;
        }
        return null;
    }

    private static <T> T stub(Class<T> clazz, InvocationHandler invocationHandler) {
        return (T)Proxy.newProxyInstance(BMSCustomRepairs.class.getClassLoader(), new Class[]{clazz}, (object, method, objectArray) -> {
            if (method.getName().equals("hashCode")) {
                return System.identityHashCode(object);
            }
            if (method.getName().equals("equals")) {
                return object == objectArray[0];
            }
            if (method.getName().equals("toString")) {
                return "BMSRepairAudit";
            }
            return invocationHandler.invoke(object, method, objectArray);
        });
    }

    private void transactionTests() {
        ItemStack itemStack = CustomStack.getInstance((String)"bms_minerals:mythril_helmet").getItemStack();
        ItemStack[] itemStackArray = new ItemStack[]{this.damaged(itemStack), CustomStack.getInstance((String)"bms_repair:mineral_armor").getItemStack(), null};
        ItemStack[] itemStackArray2 = new ItemStack[]{null};
        itemStackArray[1].setAmount(3);
        int[] nArray = new int[]{20};
        int[] nArray2 = new int[]{0};
        PlayerInventory playerInventory = BMSCustomRepairs.stub(PlayerInventory.class, (object, method, objectArray) -> switch (method.getName()) {
            case "firstEmpty" -> Integer.valueOf(0);
            case "getStorageContents" -> new ItemStack[36];
            default -> BMSCustomRepairs.blank(method.getReturnType());
        });
        Player player = BMSCustomRepairs.stub(Player.class, (object, method, objectArray) -> {
            switch (method.getName()) {
                case "getUniqueId": {
                    return new UUID(0L, 771166L);
                }
                case "getName": {
                    return "BMSRepairAudit";
                }
                case "getLevel": {
                    return nArray[0];
                }
                case "giveExpLevels": {
                    nArray[0] = nArray[0] + (Integer)objectArray[0];
                    return null;
                }
                case "getItemOnCursor": {
                    return itemStackArray2[0];
                }
                case "setItemOnCursor": {
                    itemStackArray[0] = (ItemStack)objectArray[0];
                    return null;
                }
                case "getInventory": {
                    return playerInventory;
                }
                case "getLocation": {
                    return ((World)Bukkit.getWorlds().getFirst()).getSpawnLocation();
                }
                case "getWorld": {
                    return Bukkit.getWorlds().getFirst();
                }
            }
            return BMSCustomRepairs.blank(method.getReturnType());
        });
        AnvilInventory anvilInventory = BMSCustomRepairs.stub(AnvilInventory.class, (object, method, objectArray) -> {
            switch (method.getName()) {
                case "getItem": {
                    return itemStackArray[(Integer)objectArray[0]];
                }
                case "setItem": {
                    itemStackArray[((Integer)objectArray[0]).intValue()] = (ItemStack)objectArray[1];
                    return null;
                }
                case "getType": {
                    return InventoryType.ANVIL;
                }
                case "getSize": {
                    return 3;
                }
                case "getViewers": {
                    return List.of(player);
                }
                case "getContents": {
                    return itemStackArray;
                }
            }
            return BMSCustomRepairs.blank(method.getReturnType());
        });
        AnvilView anvilView = BMSCustomRepairs.stub(AnvilView.class, (object, method, objectArray) -> {
            switch (method.getName()) {
                case "getTopInventory": {
                    return anvilInventory;
                }
                case "getBottomInventory": {
                    return playerInventory;
                }
                case "getPlayer": {
                    return player;
                }
                case "getType": {
                    return InventoryType.ANVIL;
                }
                case "getItem": {
                    return itemStackArray[(Integer)objectArray[0]];
                }
                case "setItem": {
                    itemStackArray[((Integer)objectArray[0]).intValue()] = (ItemStack)objectArray[1];
                    return null;
                }
                case "getCursor": {
                    return itemStackArray2[0];
                }
                case "setCursor": {
                    itemStackArray2[0] = (ItemStack)objectArray[0];
                    return null;
                }
                case "getRepairCost": {
                    return nArray2[0];
                }
                case "setRepairCost": {
                    nArray[0] = (Integer)objectArray[0];
                    return null;
                }
                case "getMaximumRepairCost": {
                    return 1000;
                }
                case "getRenameText": {
                    return "";
                }
                case "getInventory": {
                    return (Integer)objectArray[0] < 3 ? anvilInventory : playerInventory;
                }
                case "convertSlot": {
                    return objectArray[0];
                }
                case "getSlotType": {
                    return InventoryType.SlotType.RESULT;
                }
            }
            return BMSCustomRepairs.blank(method.getReturnType());
        });
        PrepareAnvilEvent prepareAnvilEvent = new PrepareAnvilEvent(anvilView, null);
        CAEarlyPreAnvilBypassEvent cAEarlyPreAnvilBypassEvent = new CAEarlyPreAnvilBypassEvent(prepareAnvilEvent);
        this.early(cAEarlyPreAnvilBypassEvent);
        this.check(cAEarlyPreAnvilBypassEvent.isCancelled(), "CustomAnvil recipe bypass missing");
        itemStackArray[2] = prepareAnvilEvent.getResult();
        this.check(itemStackArray[2] != null && this.damage(itemStackArray[2]) == 0 && nArray2[0] == 5, "Anvil preview incorrect");
        InventoryClickEvent inventoryClickEvent = new InventoryClickEvent((InventoryView)anvilView, InventoryType.SlotType.RESULT, 2, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        CAClickResultBypassEvent cAClickResultBypassEvent = new CAClickResultBypassEvent(inventoryClickEvent);
        this.bypass(cAClickResultBypassEvent);
        this.check(cAClickResultBypassEvent.isCancelled(), "CustomAnvil pickup bypass missing");
        this.click(inventoryClickEvent);
        this.check(inventoryClickEvent.isCancelled() && itemStackArray[0] == null && itemStackArray[1].getAmount() == 2 && itemStackArray2[0] != null && this.damage(itemStackArray2[0]) == 0 && nArray[0] == 15, "Anvil transaction did not consume exactly one kit/five levels");
        itemStackArray[0] = this.damaged(itemStack);
        itemStackArray2[0] = null;
        nArray[0] = 4;
        ItemStack itemStack2 = itemStackArray[0].clone();
        this.click(new InventoryClickEvent((InventoryView)anvilView, InventoryType.SlotType.RESULT, 2, ClickType.LEFT, InventoryAction.PICKUP_ALL));
        this.check(itemStackArray[0].equals((Object)itemStack2) && itemStackArray[1].getAmount() == 2 && nArray[0] == 4 && itemStackArray2[0] == null, "Insufficient XP transaction spent materials");
        itemStackArray[1] = CustomStack.getInstance((String)"bms_repair:crate_armor").getItemStack();
        nArray[0] = 20;
        PrepareAnvilEvent prepareAnvilEvent2 = new PrepareAnvilEvent(anvilView, null);
        this.present(prepareAnvilEvent2);
        this.check(prepareAnvilEvent2.getResult() == null, "Wrong restoration kit created preview");
        this.click(new InventoryClickEvent((InventoryView)anvilView, InventoryType.SlotType.RESULT, 2, ClickType.LEFT, InventoryAction.PICKUP_ALL));
        this.check(itemStackArray[0].equals((Object)itemStack2) && itemStackArray[1].getAmount() == 1 && nArray[0] == 20, "Wrong-kit transaction spent materials");
    }

    private void audit(CommandSender commandSender) {
        try {
            CustomStack customStack;
            ArrayList<CallSite> arrayList = new ArrayList<CallSite>();
            ArrayList<String> arrayList2 = new ArrayList<String>();
            this.check(CustomStack.getInstance((String)"bms_minerals:reinforced_binding") != null, "Binding item missing");
            for (Object object : CustomStack.getNamespacedIdsInRegistry()) {
                customStack = CustomStack.getInstance((String)object.toString());
                if (customStack == null) continue;
                try {
                    this.testStack(customStack.getItemStack(), "ia:" + String.valueOf(object), arrayList2);
                }
                catch (Exception exception) {
                    arrayList.add((CallSite)((Object)("ia:" + String.valueOf(object) + ": " + exception.getMessage())));
                }
            }
            for (Object e : (Collection)this.mythicNames.invoke(this.mythic, new Object[0])) {
                customStack = (ItemStack)this.mythicItem.invoke(this.mythic, e.toString());
                if (customStack == null) continue;
                try {
                    this.testStack((ItemStack)customStack, "mm:" + String.valueOf(e), arrayList2);
                }
                catch (Exception exception) {
                    arrayList.add((CallSite)((Object)("mm:" + String.valueOf(e) + ": " + exception.getMessage())));
                }
            }
            for (Material material : List.of(Material.DIAMOND_SWORD, Material.NETHERITE_CHESTPLATE, Material.IRON_PICKAXE)) {
                this.check(this.profile(new ItemStack(material)) == null, "Vanilla classified custom");
            }
            for (String string : this.getConfig().getConfigurationSection("kit-names").getKeys(false)) {
                customStack = CustomStack.getInstance((String)("bms_repair:" + string)).getItemStack();
                this.check(!this.accepts(new ItemStack(Material.DIAMOND_SWORD), (ItemStack)customStack), "Kit accepted vanilla");
            }
            try {
                this.transactionTests();
            }
            catch (Exception exception) {
                arrayList.add((CallSite)((Object)("Transaction tests: " + exception.getMessage())));
            }
            Files.write(this.getDataFolder().toPath().resolve("audit-errors.txt"), arrayList, new OpenOption[0]);
            this.check(arrayList.isEmpty(), arrayList.size() + " checks failed: " + String.valueOf(arrayList.stream().limit(6L).toList()));
            Files.write(this.getDataFolder().toPath().resolve("audit.txt"), arrayList2, new OpenOption[0]);
            commandSender.sendMessage("BMS CUSTOM REPAIRS AUDIT PASS: " + arrayList2.size() + " custom items; full durability, exact kits, spoof rejection, metadata and enchantments preserved; vanilla untouched.");
        }
        catch (Exception exception) {
            this.getLogger().log(Level.SEVERE, "Custom repair audit failed", exception);
            commandSender.sendMessage("BMS CUSTOM REPAIRS AUDIT FAILED: " + exception.getMessage());
        }
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (!commandSender.hasPermission("bms.repairs.admin")) {
            return true;
        }
        if (stringArray.length > 0 && stringArray[0].equalsIgnoreCase("audit")) {
            this.audit(commandSender);
            return true;
        }
        if (stringArray.length > 0 && stringArray[0].equalsIgnoreCase("reload")) {
            this.reloadConfig();
            commandSender.sendMessage("Repair profiles reloaded.");
            return true;
        }
        commandSender.sendMessage("Custom repair kits enabled; use audit or reload.");
        return true;
    }
}

