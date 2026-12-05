package bms.repairs;
import dev.lone.itemsadder.api.CustomStack;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.plugin.java.JavaPlugin;
import xyz.alexcrea.cuanvil.api.event.listener.CAEarlyPreAnvilBypassEvent;
import xyz.alexcrea.cuanvil.api.event.listener.CAClickResultBypassEvent;
import java.util.*;
import java.lang.reflect.*;
import java.nio.file.*;

public final class BMSCustomRepairs extends JavaPlugin implements Listener,CommandExecutor {
 private Object mythic;private Method mythicId,mythicItem,mythicNames;
 private final Map<UUID,Long> notices=new HashMap<>();
 public void onEnable(){saveDefaultConfig();getCommand("bmsrepairadmin").setExecutor(this);Bukkit.getPluginManager().registerEvents(this,this);
  try{Object plugin=Bukkit.getPluginManager().getPlugin("MythicMobs");mythic=plugin.getClass().getMethod("getItemManager").invoke(plugin);mythicId=mythic.getClass().getMethod("getMythicTypeFromItem",ItemStack.class);mythicItem=mythic.getClass().getMethod("getItemStack",String.class);mythicNames=mythic.getClass().getMethod("getItemNames");}catch(Exception e){throw new IllegalStateException("Mythic item identity unavailable",e);}
  getLogger().info("Enabled repair engine 1.0.2: component-safe native/ItemsAdder/Crucible durability; exact CustomAnvil kit identities.");
 }
 private String ia(ItemStack s){if(s==null||s.getType().isAir())return null;CustomStack c=CustomStack.byItemStack(s);return c==null?null:c.getNamespacedID();}
 private String mm(ItemStack s){if(s==null||s.getType().isAir())return null;try{return (String)mythicId.invoke(mythic,s);}catch(Exception e){throw new IllegalStateException(e);}}
 private boolean customMm(ItemStack s){return s!=null&&MythicBukkit.inst().getItemManager().hasCustomDurability(s);}
 private ItemStack remainingMm(ItemStack source,int remaining){ItemStack result=source.clone();var h=MythicBukkit.inst().getVolatileCodeHandler().getItemHandler();result=h.setNBTData(result,h.getNBTData(result).createBuilder().putInt("MYTHIC_CURRENT_CUSTOM_DURABILITY",remaining).build());Damageable d=(Damageable)result.getItemMeta();d.setDamage(remaining>=max(result)?0:Math.max(1,(max(result)-remaining)*Math.max(1,result.getType().getMaxDurability())/max(result)));result.setItemMeta(d);return result;}
 private int max(ItemStack s){if(s==null||!(s.getItemMeta() instanceof Damageable d))return 0;CustomStack c=CustomStack.byItemStack(s);if(c!=null&&c.hasCustomDurability())return c.getMaxDurability();if(customMm(s))return MythicBukkit.inst().getItemManager().getMaxCustomDurability(s);return d.hasMaxDamage()?d.getMaxDamage():s.getType().getMaxDurability();}
 private int damage(ItemStack s){if(s==null||!(s.getItemMeta() instanceof Damageable d))return 0;CustomStack c=CustomStack.byItemStack(s);if(c!=null&&c.hasCustomDurability())return Math.max(0,c.getMaxDurability()-c.getDurability());if(customMm(s))return Math.max(0,max(s)-MythicBukkit.inst().getItemManager().getCurrentCustomDurability(s));return d.getDamage();}
 private boolean armor(ItemStack s){String t=s.getType().name();return t.endsWith("_HELMET")||t.endsWith("_CHESTPLATE")||t.endsWith("_LEGGINGS")||t.endsWith("_BOOTS")||t.equals("ELYTRA");}
 private String profile(ItemStack s){
  if(max(s)<=0)return null;String m=mm(s);var classes=getConfig().getConfigurationSection("class-weapons");if(m!=null&&classes!=null&&classes.isString(m))return classes.getString(m);
  String id=ia(s);if(id!=null){String ns=id.split(":",2)[0];if(ns.startsWith("bms_ac_")&&getConfig().getConfigurationSection("kit-names").contains(ns.substring(7)))return ns.substring(7);if(ns.equals(getConfig().getString("mineral-namespace")))return armor(s)?"mineral_armor":"mineral_tools";
   if(getConfig().getStringList("crate-namespaces").contains(ns))return armor(s)?"crate_armor":"crate_tools";return "artisan";}
  return m==null?null:"artisan";
 }
 private boolean kit(ItemStack s){String id=ia(s);return id!=null&&id.startsWith(getConfig().getString("kit-namespace")+":");}
 private boolean accepts(ItemStack left,ItemStack right){String k=profile(left);return k!=null&&Objects.equals(ia(right),getConfig().getString("kit-namespace")+":"+k);}
 private ItemStack restored(ItemStack s){if(customMm(s))return remainingMm(s,max(s));ItemStack result=s.clone();Damageable d=(Damageable)result.getItemMeta();d.setDamage(0);result.setItemMeta(d);return result;}
 private void present(PrepareAnvilEvent e){ItemStack left=e.getInventory().getItem(0),right=e.getInventory().getItem(1);String group=profile(left);
  if(kit(right)){if(group!=null&&accepts(left,right)&&left.getAmount()==1&&damage(left)>0){e.setResult(restored(left));e.getView().setMaximumRepairCost(1000);e.getView().setRepairItemCountCost(1);e.getView().setRepairCost(getConfig().getInt("xp-levels",5));}else e.setResult(null);return;}
  // Dedicated kits are required for durability restoration of every custom item.
  if(group!=null&&e.getResult()!=null&&damage(e.getResult())<damage(left))e.setResult(null);
 }
 @EventHandler public void early(CAEarlyPreAnvilBypassEvent e){if(kit(e.getEvent().getInventory().getItem(1))){e.setCancelled(true);present(e.getEvent());}}
 @EventHandler(priority=EventPriority.HIGHEST) public void prepare(PrepareAnvilEvent e){present(e);}
 @EventHandler public void bypass(CAClickResultBypassEvent e){if(kit(e.getEvent().getView().getTopInventory().getItem(1)))e.setCancelled(true);}
 private void notice(Player p,String m){long now=System.currentTimeMillis();if(now-notices.getOrDefault(p.getUniqueId(),0L)>1000){p.sendMessage(m);notices.put(p.getUniqueId(),now);}}
 @EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent e){
  if(!(e.getView() instanceof AnvilView view)||e.getRawSlot()!=2||!(e.getWhoClicked() instanceof Player p))return;
  ItemStack left=view.getTopInventory().getItem(0),right=view.getTopInventory().getItem(1);String group=profile(left);
  if(!kit(right)){if(group!=null&&e.getCurrentItem()!=null&&damage(e.getCurrentItem())<damage(left)){e.setCancelled(true);notice(p,"§cThis custom equipment needs a forged restoration kit.");}return;}
  e.setCancelled(true);
  if(group==null||!accepts(left,right)||damage(left)<=0||left.getAmount()!=1){notice(p,"§cUse damaged custom equipment and its matching restoration kit.");return;}
  if(e.getClick()!=ClickType.LEFT&&e.getClick()!=ClickType.RIGHT&&e.getClick()!=ClickType.SHIFT_LEFT&&e.getClick()!=ClickType.SHIFT_RIGHT)return;
  boolean shift=e.isShiftClick();ItemStack cursor=p.getItemOnCursor();if(shift?p.getInventory().firstEmpty()<0:cursor!=null&&!cursor.getType().isAir()){notice(p,"§cMake room before taking the repaired item.");return;}
  int levels=getConfig().getInt("xp-levels",5);if(p.getLevel()<levels){notice(p,"§cYou need "+levels+" XP levels for this repair.");return;}
  ItemStack result=restored(left);int missing=damage(left);
  view.getTopInventory().setItem(2,null);view.getTopInventory().setItem(0,null);if(right.getAmount()==1)view.getTopInventory().setItem(1,null);else{ItemStack remain=right.clone();remain.setAmount(right.getAmount()-1);view.getTopInventory().setItem(1,remain);}
  p.giveExpLevels(-levels);if(shift)p.getInventory().addItem(result);else p.setItemOnCursor(result);
  p.playSound(p.getLocation(),Sound.BLOCK_ANVIL_USE,1,1);p.sendMessage("§aEquipment fully restored. §7Consumed 1 restoration kit and "+levels+" XP levels.");
  getLogger().info("REPAIR player="+p.getUniqueId()+" profile="+group+" restored="+missing+" kit=1 xp="+levels);p.saveData();
 }
 private void check(boolean ok,String why){if(!ok)throw new IllegalStateException(why);}
 private ItemStack damaged(ItemStack source){if(customMm(source))return remainingMm(source,Math.max(1,max(source)/3));ItemStack result=source.clone();Damageable d=(Damageable)result.getItemMeta();d.setDamage(Math.max(1,max(source)/2));result.setItemMeta(d);return result;}
 private void testStack(ItemStack fresh,String id,List<String> report){
  String group=profile(fresh);if(group==null)return;CustomStack cs=CustomStack.getInstance("bms_repair:"+group);check(cs!=null,"Missing kit for "+id+" / "+group);
  ItemStack worn=damaged(fresh),before=worn.clone(),fixed=restored(worn);check(damage(worn)>0,"Could not damage test item "+id);check(damage(fixed)==0,"Repair did not restore "+id);check(worn.equals(before),"Repair mutated input "+id);check(accepts(worn,cs.getItemStack()),"Correct kit refused "+id);check(!accepts(worn,new ItemStack(cs.getItemStack().getType())),"Plain material spoof accepted "+id);
  check(Objects.equals(ia(worn),ia(fixed))&&Objects.equals(mm(worn),mm(fixed)),"Custom identity changed "+id);check(fresh.getEnchantments().equals(fixed.getEnchantments()),"Enchantments changed "+id);
  check(fresh.getItemMeta().getAttributeModifiers()==null?fixed.getItemMeta().getAttributeModifiers()==null:fresh.getItemMeta().getAttributeModifiers().equals(fixed.getItemMeta().getAttributeModifiers()),"Attributes changed "+id);
  check(Objects.equals(fresh.getItemMeta().itemName(),fixed.getItemMeta().itemName()),"Item name changed "+id);check(Objects.equals(fresh.getItemMeta().displayName(),fixed.getItemMeta().displayName()),"Display name changed "+id);check(Objects.equals(fresh.getItemMeta().lore(),fixed.getItemMeta().lore()),"Lore changed "+id);
  ItemStack expected=restored(fresh);check(expected.isSimilar(fixed),"Other item components changed "+id);
  report.add(id+" -> "+group+" PASS max="+max(fresh));
 }
 private static Object blank(Class<?> c){if(!c.isPrimitive())return null;if(c==boolean.class)return false;if(c==int.class)return 0;if(c==long.class)return 0L;if(c==float.class)return 0F;if(c==double.class)return 0D;if(c==short.class)return (short)0;if(c==byte.class)return (byte)0;return null;}
 @SuppressWarnings("unchecked") private static <T>T stub(Class<T> type,InvocationHandler h){return (T)Proxy.newProxyInstance(BMSCustomRepairs.class.getClassLoader(),new Class[]{type},(o,m,a)->{if(m.getName().equals("hashCode"))return System.identityHashCode(o);if(m.getName().equals("equals"))return o==a[0];if(m.getName().equals("toString"))return "BMSRepairAudit";return h.invoke(o,m,a);});}
 private void transactionTests(){
  ItemStack fresh=CustomStack.getInstance("bms_minerals:mythril_helmet").getItemStack();
  ItemStack[] slots={damaged(fresh),CustomStack.getInstance("bms_repair:mineral_armor").getItemStack(),null},cursor={null};slots[1].setAmount(3);int[] xp={20},cost={0};
  PlayerInventory pi=stub(PlayerInventory.class,(o,m,a)->switch(m.getName()){case "firstEmpty"->0;case "getStorageContents"->new ItemStack[36];default->blank(m.getReturnType());});
  Player player=stub(Player.class,(o,m,a)->{switch(m.getName()){case "getUniqueId":return new UUID(0,771166);case "getName":return "BMSRepairAudit";case "getLevel":return xp[0];case "giveExpLevels":xp[0]+=(int)a[0];return null;case "getItemOnCursor":return cursor[0];case "setItemOnCursor":cursor[0]=(ItemStack)a[0];return null;case "getInventory":return pi;case "getLocation":return Bukkit.getWorlds().getFirst().getSpawnLocation();case "getWorld":return Bukkit.getWorlds().getFirst();default:return blank(m.getReturnType());}});
  AnvilInventory inv=stub(AnvilInventory.class,(o,m,a)->{switch(m.getName()){case "getItem":return slots[(int)a[0]];case "setItem":slots[(int)a[0]]=(ItemStack)a[1];return null;case "getType":return InventoryType.ANVIL;case "getSize":return 3;case "getViewers":return List.of(player);case "getContents":return slots;default:return blank(m.getReturnType());}});
  AnvilView view=stub(AnvilView.class,(o,m,a)->{switch(m.getName()){case "getTopInventory":return inv;case "getBottomInventory":return pi;case "getPlayer":return player;case "getType":return InventoryType.ANVIL;case "getItem":return slots[(int)a[0]];case "setItem":slots[(int)a[0]]=(ItemStack)a[1];return null;case "getCursor":return cursor[0];case "setCursor":cursor[0]=(ItemStack)a[0];return null;case "getRepairCost":return cost[0];case "setRepairCost":cost[0]=(int)a[0];return null;case "getMaximumRepairCost":return 1000;case "getRenameText":return "";case "getInventory":return (int)a[0]<3?inv:pi;case "convertSlot":return a[0];case "getSlotType":return InventoryType.SlotType.RESULT;default:return blank(m.getReturnType());}});
  PrepareAnvilEvent prepare=new PrepareAnvilEvent(view,null);CAEarlyPreAnvilBypassEvent early=new CAEarlyPreAnvilBypassEvent(prepare);early(early);check(early.isCancelled(),"CustomAnvil recipe bypass missing");slots[2]=prepare.getResult();check(slots[2]!=null&&damage(slots[2])==0&&cost[0]==5,"Anvil preview incorrect");
  InventoryClickEvent take=new InventoryClickEvent(view,InventoryType.SlotType.RESULT,2,ClickType.LEFT,InventoryAction.PICKUP_ALL);CAClickResultBypassEvent bypass=new CAClickResultBypassEvent(take);bypass(bypass);check(bypass.isCancelled(),"CustomAnvil pickup bypass missing");click(take);
  check(take.isCancelled()&&slots[0]==null&&slots[1].getAmount()==2&&cursor[0]!=null&&damage(cursor[0])==0&&xp[0]==15,"Anvil transaction did not consume exactly one kit/five levels");
  slots[0]=damaged(fresh);cursor[0]=null;xp[0]=4;ItemStack original=slots[0].clone();click(new InventoryClickEvent(view,InventoryType.SlotType.RESULT,2,ClickType.LEFT,InventoryAction.PICKUP_ALL));check(slots[0].equals(original)&&slots[1].getAmount()==2&&xp[0]==4&&cursor[0]==null,"Insufficient XP transaction spent materials");
  slots[1]=CustomStack.getInstance("bms_repair:crate_armor").getItemStack();xp[0]=20;PrepareAnvilEvent wrong=new PrepareAnvilEvent(view,null);present(wrong);check(wrong.getResult()==null,"Wrong restoration kit created preview");click(new InventoryClickEvent(view,InventoryType.SlotType.RESULT,2,ClickType.LEFT,InventoryAction.PICKUP_ALL));check(slots[0].equals(original)&&slots[1].getAmount()==1&&xp[0]==20,"Wrong-kit transaction spent materials");
 }
 private void audit(CommandSender sender){try{
  List<String> errors=new ArrayList<>();List<String> report=new ArrayList<>();check(CustomStack.getInstance("bms_minerals:reinforced_binding")!=null,"Binding item missing");for(Object id:CustomStack.getNamespacedIdsInRegistry()){CustomStack c=CustomStack.getInstance(id.toString());if(c!=null){try{testStack(c.getItemStack(),"ia:"+id,report);}catch(Exception error){errors.add("ia:"+id+": "+error.getMessage());}}}
  for(Object id:(Collection<?>)mythicNames.invoke(mythic)){ItemStack s=(ItemStack)mythicItem.invoke(mythic,id.toString());if(s!=null){try{testStack(s,"mm:"+id,report);}catch(Exception error){errors.add("mm:"+id+": "+error.getMessage());}}}
  for(var mat:List.of(Material.DIAMOND_SWORD,Material.NETHERITE_CHESTPLATE,Material.IRON_PICKAXE))check(profile(new ItemStack(mat))==null,"Vanilla classified custom");
  for(String id:getConfig().getConfigurationSection("kit-names").getKeys(false)){ItemStack s=CustomStack.getInstance("bms_repair:"+id).getItemStack();check(!accepts(new ItemStack(Material.DIAMOND_SWORD),s),"Kit accepted vanilla");}
  try{transactionTests();}catch(Exception error){errors.add("Transaction tests: "+error.getMessage());}
  Files.write(getDataFolder().toPath().resolve("audit-errors.txt"),errors);check(errors.isEmpty(),errors.size()+" checks failed: "+errors.stream().limit(6).toList());Files.write(getDataFolder().toPath().resolve("audit.txt"),report);sender.sendMessage("BMS CUSTOM REPAIRS AUDIT PASS: "+report.size()+" custom items; full durability, exact kits, spoof rejection, metadata and enchantments preserved; vanilla untouched.");
 }catch(Exception e){getLogger().log(java.util.logging.Level.SEVERE,"Custom repair audit failed",e);sender.sendMessage("BMS CUSTOM REPAIRS AUDIT FAILED: "+e.getMessage());}}
 public boolean onCommand(CommandSender sender,Command command,String label,String[] args){if(!sender.hasPermission("bms.repairs.admin"))return true;if(args.length>0&&args[0].equalsIgnoreCase("audit")){audit(sender);return true;}if(args.length>0&&args[0].equalsIgnoreCase("reload")){reloadConfig();sender.sendMessage("Repair profiles reloaded.");return true;}sender.sendMessage("Custom repair kits enabled; use audit or reload.");return true;}
}
