package net.tfminecraft.gunsandgadgets.manager.inventory;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.lumine.mythic.lib.api.item.NBTItem;
import java.util.*;
import net.tfminecraft.gunsandgadgets.HolderLookupServerMock;
import net.tfminecraft.gunsandgadgets.GunsAndGadgets;
import net.tfminecraft.gunsandgadgets.cache.Cache;
import net.tfminecraft.gunsandgadgets.guns.*;
import net.tfminecraft.gunsandgadgets.guns.parts.*;
import net.tfminecraft.gunsandgadgets.guns.skins.*;
import net.tfminecraft.gunsandgadgets.guns.stats.Stats;
import net.tfminecraft.gunsandgadgets.loader.*;
import net.tfminecraft.gunsandgadgets.util.LegacyModelData;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.objects.api.subapi.ItemSkinPreserver;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.*;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.*;
import net.tfminecraft.gunsandgadgets.Said;
import net.tfminecraft.gunsandgadgets.util.Texts;

class InventoryManagerTest {
  ServerMock server;
  PlayerMock player;
  GunsAndGadgets plugin;
  InventoryManager manager;
  GunPart action;
  SkinData skin;
  MockedStatic<GunsAndGadgets> plugins;
  MockedStatic<TLibs> libs;
  MockedStatic<ItemSkinPreserver> appearance;
  MockedStatic<LegacyModelData> model;
  MockedStatic<NBTItem> nbt;
  NBTItem nbtItem;
  ItemAPI items;
  int oldSlot;
  boolean oldRequire;
  Map<GunType, List<String>> oldRequired;
  HashMap<GunType, String> oldOutputs;

  @BeforeEach
  void setup() {
    server = MockBukkit.mock(new HolderLookupServerMock());
    player = server.addPlayer();
    manager = new InventoryManager();
    plugin = mock(GunsAndGadgets.class);
    when(plugin.namespace()).thenReturn("gunsandgadgets");
    plugins = mockStatic(GunsAndGadgets.class);
    plugins.when(GunsAndGadgets::getInstance).thenReturn(plugin);
    libs = mockStatic(TLibs.class);
    items = mock(ItemAPI.class, RETURNS_DEEP_STUBS);
    libs.when(TLibs::getItemAPI).thenReturn(items);
    when(items.getCreator().getItemFromPath(anyString()))
        .thenAnswer(i -> new ItemStack(Material.STICK));
    appearance = mockStatic(ItemSkinPreserver.class);
    appearance.when(() -> ItemSkinPreserver.hasSkinData(any())).thenReturn(true);
    appearance
        .when(() -> ItemSkinPreserver.applyAppearanceFromSkin(any(), any()))
        .thenAnswer(i -> i.getArgument(1));
    model = mockStatic(LegacyModelData.class);
    nbt = mockStatic(NBTItem.class);
    nbtItem = mock(NBTItem.class);
    nbt.when(() -> NBTItem.get(any(ItemStack.class))).thenReturn(nbtItem);
    oldSlot = Cache.outputSlot;
    oldRequire = Cache.requireInput;
    oldRequired = Cache.requiredParts;
    oldOutputs = Cache.outputItems;
    Cache.outputSlot = 26;
    Cache.requireInput = true;
    Cache.requiredParts = new HashMap<>();
    Cache.outputItems = new HashMap<>();
    action = part("flintlock", "action", 1);
    skin = mock(SkinData.class);
    when(skin.getId()).thenReturn("rifle_flintlock");
    when(skin.getTypes()).thenReturn(List.of("rifle", "pistol", "shotgun", "launcher"));
    when(skin.parseModel(any())).thenReturn(new ItemStack(Material.STICK));
    SkinLoader.get().put("rifle_flintlock", skin);
  }

  @AfterEach
  void close() {
    SelectedPartsManager.clear(player);
    PartLoader.clear();
    PartDataLoader.clear();
    SkinLoader.clear();
    AmmunitionLoader.clear();
    Cache.outputSlot = oldSlot;
    Cache.requireInput = oldRequire;
    Cache.requiredParts = oldRequired;
    Cache.outputItems = oldOutputs;
    nbt.close();
    model.close();
    appearance.close();
    libs.close();
    plugins.close();
    MockBukkit.unmock();
  }

  GunPart part(String id, String category, int slot) {
    var config = new YamlConfiguration();
    config.set("slot", slot);
    PartData data = new PartData(category, config);
    PartDataLoader.get().put(category, data);
    GunPart p = mock(GunPart.class);
    when(p.getId()).thenReturn(id);
    when(p.getBaseId()).thenReturn(id);
    when(p.getSkinBase()).thenReturn(id);
    when(p.getName()).thenReturn(id);
    when(p.getItemKey()).thenReturn("v.stick");
    when(p.getPartType()).thenReturn(data);
    when(p.getGunTypes()).thenReturn(Set.of(GunType.values()));
    when(p.isEnabledForCrafting()).thenAnswer(i -> !p.isDisabled());
    when(p.getSoundPitch()).thenReturn(1.0);
    when(p.getSoundVolume()).thenReturn(1.0);
    when(p.getSmoke()).thenReturn(1.0);
    PartLoader.get().put(id, p);
    PartLoader.getOrdered().add(p);
    return p;
  }

  NamespacedKey key(String name) {
    return new NamespacedKey(plugin, name);
  }

  ItemStack output(GunPart... parts) {
    return manager.createOutputItem(GunType.RIFLE, List.of(parts), false);
  }

  String string(ItemStack item, String name) {
    return item.getItemMeta()
        .getPersistentDataContainer()
        .get(key(name), PersistentDataType.STRING);
  }

  /** A menu button as the menus mark it; what it is called doesn't matter. */
  ItemStack button(String id) {
    var item = named("whatever it is called");
    var meta = item.getItemMeta();
    meta.getPersistentDataContainer().set(key("menu_button"), PersistentDataType.STRING, id);
    item.setItemMeta(meta);
    return item;
  }

  ItemStack named(String name) {
    var item = new ItemStack(Material.PAPER);
    var m = item.getItemMeta();
    m.setDisplayName(name);
    item.setItemMeta(m);
    return item;
  }

  InventoryClickEvent click(InventoryHolder holder, int slot, ItemStack item) {
    var e = mock(InventoryClickEvent.class);
    when(e.getWhoClicked()).thenReturn(player);
    var inventory = server.createInventory(holder, 27);
    when(e.getInventory()).thenReturn(inventory);
    when(e.getSlot()).thenReturn(slot);
    when(e.getCurrentItem()).thenReturn(item);
    return e;
  }

  @Test
  void outputContainsIdentityTypeSkinAndCraftProvenance() {
    var item = output(action);
    assertNotNull(UUID.fromString(string(item, "gun_id")));
    assertEquals("RIFLE", string(item, "gun_type"));
    assertEquals("rifle_flintlock", string(item, "skin_id"));
    assertNotNull(string(item, "gg_craft_parts"));
    assertTrue(item.getItemMeta().getPersistentDataContainer().has(key("accuracy_salt")));
  }

  @Test
  void previewDoesNotStampCraftProvenance() {
    var item = manager.createOutputItem(GunType.RIFLE, List.of(action), true);
    assertNull(string(item, "gg_craft_parts"));
  }

  @Test
  void disabledAndMissingRequiredPartsProduceBarrier() {
    when(action.isDisabled()).thenReturn(true);
    assertEquals(Material.BARRIER, output(action).getType());
    when(action.isDisabled()).thenReturn(false);
    Cache.requiredParts.put(GunType.RIFLE, List.of("action", "barrel"));
    assertEquals(Material.BARRIER, output(action).getType());
    var barrel = part("long", "barrel", 2);
    assertNotEquals(Material.BARRIER, output(barrel, action).getType());
  }

  @Test
  void highestWeightedNameFragmentsAreOrderedAndOverrideCanReplaceAll() {
    var barrel = part("long", "barrel", 2);
    when(action.getNameImpacts())
        .thenReturn(
            List.of(new GunPart.NameImpact("Rifle", 2, 1), new GunPart.NameImpact("Common", 0, 1)));
    when(barrel.getNameImpacts())
        .thenReturn(
            List.of(new GunPart.NameImpact("Fine", 0, 2), new GunPart.NameImpact("Ignored", 0, 1)));
    assertEquals("§7Fine Rifle", output(action, barrel).getItemMeta().getDisplayName());
    when(barrel.getNameImpacts()).thenReturn(List.of(new GunPart.NameImpact("Unique", -1, 1)));
    assertEquals("§7Unique", output(action, barrel).getItemMeta().getDisplayName());
  }

  @Test
  void incompatibleClassesAreReportedAndUnrestrictedPartsIgnored() {
    var barrel = part("long", "barrel", 2);
    var free = part("plain", "stock", 3);
    when(free.getClassRequirements()).thenReturn(List.of());
    assertFalse(manager.hasClassConflict(player, List.of(action, barrel, free)));
    when(action.getClassRequirements()).thenReturn(List.of("ranger", "mage"));
    when(barrel.getClassRequirements()).thenReturn(List.of("mage"));
    assertFalse(manager.hasClassConflict(player, List.of(action, barrel)));
    when(barrel.getClassRequirements()).thenReturn(List.of("warrior"));
    assertTrue(manager.hasClassConflict(player, List.of(action, barrel, free)));
    assertEquals(Material.STICK, output(action, barrel).getType());
  }

  @Test
  void compatibleClassRequirementOnUntypedItemPreservesItem() {
    when(action.getClassRequirements()).thenReturn(List.of("ranger"));
    assertEquals(Material.STICK, output(action).getType());
  }

  @Test
  void twoHandedUntypedItemIsPreserved() {
    when(action.isTwoHanded()).thenReturn(true);
    assertEquals(Material.STICK, output(action).getType());
  }

  @Test
  void rebuildingPreservesIdentitySaltAndAmmoRuntime() {
    var previous = output(action);
    var m = previous.getItemMeta();
    var p = m.getPersistentDataContainer();
    p.set(key("bullets_loaded"), PersistentDataType.INTEGER, 4);
    p.set(key("ammo_loaded"), PersistentDataType.STRING, "shot");
    p.set(key("reload_ammo"), PersistentDataType.STRING, "shot");
    p.set(key("reload_amount"), PersistentDataType.INTEGER, 2);
    p.set(key("last_fire"), PersistentDataType.LONG, 123L);
    p.set(key("ammo_selected"), PersistentDataType.STRING, "steel");
    previous.setItemMeta(m);
    var rebuilt = manager.rebuildFromParts(previous, GunType.RIFLE, List.of(action));
    assertEquals(string(previous, "gun_id"), string(rebuilt, "gun_id"));
    for (var key : List.of("accuracy_salt", "bullets_loaded", "reload_amount"))
      assertEquals(
          previous
              .getItemMeta()
              .getPersistentDataContainer()
              .get(key(key), PersistentDataType.INTEGER),
          rebuilt
              .getItemMeta()
              .getPersistentDataContainer()
              .get(key(key), PersistentDataType.INTEGER));
    assertEquals("shot", string(rebuilt, "ammo_loaded"));
    assertEquals("shot", string(rebuilt, "reload_ammo"));
    assertEquals("steel", string(rebuilt, "ammo_selected"));
    assertEquals(
        123L,
        rebuilt
            .getItemMeta()
            .getPersistentDataContainer()
            .get(key("last_fire"), PersistentDataType.LONG));
  }

  @Test
  void rebuildingWithoutRuntimeGeneratesIdentityAndLeavesAmmoAbsent() {
    var old = named("old");
    var rebuilt = manager.rebuildFromParts(old, GunType.RIFLE, List.of(action));
    assertNotNull(string(rebuilt, "gun_id"));
    assertNull(string(rebuilt, "ammo_loaded"));
    assertNull(string(rebuilt, "reload_ammo"));
    assertNull(string(rebuilt, "ammo_selected"));
    assertFalse(rebuilt.getItemMeta().getPersistentDataContainer().has(key("bullets_loaded")));
  }

  @Test
  void calibersCombineUnlessLastPartOverridesThemAll() {
    var barrel = part("long", "barrel", 2);
    when(action.getCalibers()).thenReturn(List.of("known", "unknown"));
    var config = new YamlConfiguration();
    AmmunitionLoader.get()
        .put(
            "known",
            new net.tfminecraft.gunsandgadgets.guns.ammunition.Ammunition("known", config));
    var multi = output(action);
    assertEquals("known;unknown", string(multi, "calibers"));
    assertTrue(multi.getItemMeta().getLore().contains("§8Swap hands to change shot"));
    when(barrel.getCaliberOverrides()).thenReturn(List.of("override1", "override2"));
    assertEquals("override1;override2", string(output(action, barrel), "calibers"));
    when(action.getCaliberOverrides()).thenReturn(List.of("first"));
    assertEquals("override1;override2", string(output(action, barrel), "calibers"));
    var single = output(barrel, action);
    assertEquals("first", string(single, "calibers"));
    assertFalse(single.getItemMeta().getLore().stream().anyMatch(l -> l.contains("Crouch")));
    when(action.getCalibers()).thenReturn(List.of());
    when(action.getCaliberOverrides()).thenReturn(null);
    assertNull(string(output(action), "calibers"));
  }

  @Test
  void soundOverridesReplaceNormalSoundsAndFilterGunType() {
    var wrong = new GunPart.PartSound(List.of("wrong"), GunType.PISTOL);
    var blank = new GunPart.PartSound(List.of(), null);
    var normal = new GunPart.PartSound(List.of("bang", "bang2"), null);
    when(action.getSounds()).thenReturn(Map.of(SoundType.SHOOT, List.of(wrong, blank, normal)));
    assertEquals("bang,bang2", string(output(action), "shoot_sounds"));
    when(action.getSoundOverrides())
        .thenReturn(
            Map.of(
                SoundType.SHOOT,
                List.of(wrong, blank, new GunPart.PartSound(List.of("quiet"), GunType.RIFLE))));
    assertEquals("quiet", string(output(action), "shoot_sounds"));
  }

  @Test
  void majorityTierIsWrittenIntoOutput() {
    when(action.hasTier()).thenReturn(true);
    when(action.getTier()).thenReturn(3);
    var item = output(action);
    assertEquals(
        3,
        item.getItemMeta()
            .getPersistentDataContainer()
            .get(key("gg_majority_tier"), PersistentDataType.INTEGER));
  }

  @Test
  void typeButtonsShowSteelGunsWhenTypeIconsAreSet() {
    try (var looks = mockStatic(net.tfminecraft.gunsandgadgets.guns.skins.ForgedLook.class)) {
      looks.when(net.tfminecraft.gunsandgadgets.guns.skins.ForgedLook::typeIconsOn).thenReturn(true);
      manager.openTypeSelection(player);
      assertEquals(org.bukkit.Material.STONE_HOE, player.getOpenInventory().getTopInventory().getItem(0).getType());
      manager.openCraftingInventory(player);
      assertEquals(org.bukkit.Material.STONE_HOE, player.getOpenInventory().getTopInventory().getItem(0).getType());
      looks.verify(() -> net.tfminecraft.gunsandgadgets.guns.skins.ForgedLook.applyTypeIcon(any(), any()), atLeast(2));
    }
  }

  @Test
  void partScreensAreTitledByCategory() {
    assertEquals("Barrel", InventoryManager.categoryName("barrel", GunType.RIFLE));
    assertEquals("Stock", InventoryManager.categoryName("stock", GunType.RIFLE));
    assertEquals("Grip", InventoryManager.categoryName("STOCK", GunType.PISTOL));
    assertEquals("Fire pin", InventoryManager.categoryName("fire_pin", GunType.PISTOL));
    assertEquals("", InventoryManager.categoryName("", GunType.RIFLE));
  }

  @Test
  void typeMenuContainsEveryGunType() {
    manager.openTypeSelection(player);
    var top = player.getOpenInventory().getTopInventory();
    assertInstanceOf(TypeSelectionHolder.class, top.getHolder());
    for (int i = 0; i < GunType.values().length; i++)
      assertEquals(
          Texts.line("menu.gun-type", "type", GunType.values()[i].getDisplayName()),
          top.getItem(i).getItemMeta().getDisplayName());
  }

  @Test
  void assemblyShowsAvailablePartsMissingCategoriesAndSkipsInvalidSlots() {
    part("bad0", "zero", 0);
    part("bad27", "outside", 27);
    var restricted = part("locked", "barrel", 2);
    when(restricted.getPermissions()).thenReturn(List.of("special"));
    manager.openCraftingInventory(player);
    var top = player.getOpenInventory().getTopInventory();
    assertInstanceOf(AssemblyHolder.class, top.getHolder());
    assertEquals("flintlock", string(top.getItem(1), "part_id"));
    assertEquals(Material.BARRIER, top.getItem(2).getType());
    assertEquals(Material.STICK, top.getItem(26).getType());
  }

  @Test
  void partMenuFiltersCategoryTypeDisabledAndPermissions() {
    var wrong = part("wrong", "barrel", 2);
    var pistol = part("pistol", "action", 1);
    when(pistol.getGunTypes()).thenReturn(Set.of(GunType.PISTOL));
    var disabled = part("disabled", "action", 1);
    when(disabled.isDisabled()).thenReturn(true);
    var locked = part("locked", "action", 1);
    when(locked.getPermissions()).thenReturn(List.of("missing"));
    manager.openPartSelection(player, "action");
    var top = player.getOpenInventory().getTopInventory();
    assertEquals("flintlock", string(top.getItem(0), "part_id"));
    assertNull(top.getItem(1));
    assertEquals(Material.ARROW, top.getItem(8).getType());
    manager.openPartSelection(player, "absent");
    assertEquals(
        Material.BARRIER, player.getOpenInventory().getTopInventory().getItem(4).getType());
  }

  @Test
  void partLoreShowsTiersStatsAndCosts() {
    when(action.hasTier()).thenReturn(true);
    when(action.getTier()).thenReturn(2);
    when(action.getLore()).thenReturn(List.of("Detail"));
    when(action.getStats())
        .thenReturn(
            Map.of(
                Stats.values()[0],
                -1.0,
                Stats.values()[1],
                0.0,
                Stats.values()[2],
                2.5,
                Stats.values()[3],
                5.0,
                Stats.values()[4],
                8.0));
    when(action.hasCost()).thenReturn(true);
    when(action.getCost()).thenReturn(Map.of("v.iron_ingot", 2));
    manager.openPartSelection(player, "action");
    var item = player.getOpenInventory().getTopInventory().getItem(0);
    assertTrue(item.getItemMeta().getLore().stream().anyMatch(l -> l.contains("Detail")));
    assertTrue(item.getItemMeta().getLore().stream().anyMatch(l -> l.contains("Input:")));
    Cache.requireInput = false;
    manager.openPartSelection(player, "action");
    assertFalse(
        player.getOpenInventory().getTopInventory().getItem(0).getItemMeta().getLore().stream()
            .anyMatch(l -> l.contains("Input:")));
  }

  @Test
  void selectedPartSurvivesOrFallsBackWhenInvalid() {
    var other = part("second", "action", 1);
    SelectedPartsManager.set(player, "action", "SECOND");
    assertEquals(
        List.of(other), new ArrayList<>(manager.collectPartsForPlayer(player, GunType.RIFLE)));
    when(other.isDisabled()).thenReturn(true);
    assertEquals(
        List.of(action), new ArrayList<>(manager.collectPartsForPlayer(player, GunType.RIFLE)));
    SelectedPartsManager.set(player, "action", "removed");
    assertEquals(
        List.of(action), new ArrayList<>(manager.collectPartsForPlayer(player, GunType.RIFLE)));
    when(action.getGunTypes()).thenReturn(Set.of(GunType.PISTOL));
    assertTrue(manager.collectPartsForPlayer(player, GunType.RIFLE).isEmpty());
  }

  @Test
  void partPermissionsAllowAnyMatchingPermissionAndTutorialBypass() {
    when(action.getPermissions()).thenReturn(List.of("absent", "allowed"));
    assertTrue(manager.collectPartsForPlayer(player, GunType.RIFLE).isEmpty());
    player.setOp(true);
    assertEquals(1, manager.collectPartsForPlayer(player, GunType.RIFLE).size());
    player.setOp(false);
    Cache.requireInput = false;
    assertEquals(1, manager.collectPartsForPlayer(player, GunType.RIFLE).size());
  }

  @Test
  void assemblyClicksOpenTypeAndPartMenusOnlyOnValidSlots() {
    var event = click(new AssemblyHolder(), 0, named("type"));
    manager.onInventoryClick(event);
    verify(event).setCancelled(true);
    assertInstanceOf(
        TypeSelectionHolder.class, player.getOpenInventory().getTopInventory().getHolder());
    event = click(new AssemblyHolder(), 1, named("part"));
    manager.onInventoryClick(event);
    assertInstanceOf(
        PartSelectionHolder.class, player.getOpenInventory().getTopInventory().getHolder());
    for (var item :
        Arrays.asList(
            null,
            new ItemStack(Material.GRAY_STAINED_GLASS_PANE),
            new ItemStack(Material.BARRIER))) {
      manager.onInventoryClick(click(new AssemblyHolder(), 2, item));
    }
    manager.onInventoryClick(click(new AssemblyHolder(), 26, named("output")));
    manager.onInventoryClick(click(new AssemblyHolder(), 9, named("unknown")));
  }

  @Test
  void selectingTypeClearsSelectedPartsAndReopensAssembly() {
    SelectedPartsManager.set(player, "action", "flintlock");
    manager.onInventoryClick(click(new TypeSelectionHolder(), 1, button("PISTOL")));
    assertEquals(GunType.PISTOL, TypeSelectionManager.getSelectedType(player));
    assertNull(SelectedPartsManager.get(player, "action"));
    assertInstanceOf(AssemblyHolder.class, player.getOpenInventory().getTopInventory().getHolder());
  }

  @Test
  void selectingPartStoresIdAndBackButtonsReturnToAssembly() {
    var item = named("part");
    var m = item.getItemMeta();
    m.getPersistentDataContainer().set(key("part_id"), PersistentDataType.STRING, "flintlock");
    item.setItemMeta(m);
    manager.onInventoryClick(click(new PartSelectionHolder("action"), 0, item));
    assertEquals("flintlock", SelectedPartsManager.get(player, "action"));
    manager.onInventoryClick(click(new PartSelectionHolder("action"), 8, button("back")));
    manager.onInventoryClick(click(new TypeSelectionHolder(), 8, button("back")));
    assertInstanceOf(AssemblyHolder.class, player.getOpenInventory().getTopInventory().getHolder());
  }

  @Test
  void irrelevantAndEmptyMenuClicksAreIgnored() {
    var e = mock(InventoryClickEvent.class);
    when(e.getWhoClicked()).thenReturn(mock(org.bukkit.entity.HumanEntity.class));
    manager.onInventoryClick(e);
    verify(e, never()).setCancelled(anyBoolean());
    for (var holder : List.of(new TypeSelectionHolder(), new PartSelectionHolder("action"))) {
      manager.onInventoryClick(click(holder, 0, null));
      manager.onInventoryClick(click(holder, 0, named("unknown")));
    }
    manager.onInventoryClick(click(null, 0, named("unknown")));
  }

  @Test
  void typedOutputAppliesClassIntersectionAndTwoHandedHistory() {
    var oldMythic = io.lumine.mythic.lib.MythicLib.plugin;
    var oldItems = net.Indyuce.mmoitems.MMOItems.plugin;
    io.lumine.mythic.lib.MythicLib.plugin =
        mock(io.lumine.mythic.lib.MythicLib.class, RETURNS_DEEP_STUBS);
    net.Indyuce.mmoitems.MMOItems.plugin =
        mock(net.Indyuce.mmoitems.MMOItems.class, RETURNS_DEEP_STUBS);
    when(net.Indyuce.mmoitems.MMOItems.plugin.namespace()).thenReturn("mmoitems");
    when(io.lumine.mythic.lib.MythicLib.plugin.namespace()).thenReturn("mythiclib");
    when(nbtItem.hasType()).thenReturn(true);
    when(action.getClassRequirements()).thenReturn(List.of("ranger"));
    when(action.isTwoHanded()).thenReturn(true);
    var classHistory = mock(net.Indyuce.mmoitems.stat.type.StatHistory.class);
    var handHistory = mock(net.Indyuce.mmoitems.stat.type.StatHistory.class);
    var original = new net.Indyuce.mmoitems.stat.data.StringListData(List.of("old"));
    when(classHistory.getOriginalData()).thenReturn(original);
    try (var live =
        mockConstruction(
            net.Indyuce.mmoitems.api.item.mmoitem.LiveMMOItem.class,
            withSettings().defaultAnswer(RETURNS_DEEP_STUBS),
            (mock, context) -> {
              when(mock.computeStatHistory(net.Indyuce.mmoitems.ItemStats.REQUIRED_CLASS))
                  .thenReturn(classHistory);
              when(mock.computeStatHistory(net.Indyuce.mmoitems.ItemStats.TWO_HANDED))
                  .thenReturn(handHistory);
              when(mock.newBuilder().build()).thenAnswer(i -> new ItemStack(Material.STICK));
            })) {
      output(action);
      assertEquals(List.of("ranger"), original.getList());
      verify(handHistory)
          .setOriginalData(
              argThat(
                  d -> d instanceof net.Indyuce.mmoitems.stat.data.BooleanData b && b.isEnabled()));
      assertEquals(2, live.constructed().size());
    } finally {
      io.lumine.mythic.lib.MythicLib.plugin = oldMythic;
      net.Indyuce.mmoitems.MMOItems.plugin = oldItems;
    }
  }

  @Test
  void typedOutputWithoutHistoryStillBuilds() {
    var oldMythic = io.lumine.mythic.lib.MythicLib.plugin;
    var oldItems = net.Indyuce.mmoitems.MMOItems.plugin;
    io.lumine.mythic.lib.MythicLib.plugin =
        mock(io.lumine.mythic.lib.MythicLib.class, RETURNS_DEEP_STUBS);
    net.Indyuce.mmoitems.MMOItems.plugin =
        mock(net.Indyuce.mmoitems.MMOItems.class, RETURNS_DEEP_STUBS);
    when(net.Indyuce.mmoitems.MMOItems.plugin.namespace()).thenReturn("mmoitems");
    when(io.lumine.mythic.lib.MythicLib.plugin.namespace()).thenReturn("mythiclib");
    when(nbtItem.hasType()).thenReturn(true);
    when(action.getClassRequirements()).thenReturn(List.of("ranger"));
    when(action.isTwoHanded()).thenReturn(true);
    try (var live =
        mockConstruction(
            net.Indyuce.mmoitems.api.item.mmoitem.LiveMMOItem.class,
            withSettings().defaultAnswer(RETURNS_DEEP_STUBS),
            (mock, context) -> {
              when(mock.computeStatHistory(any())).thenReturn(null);
              when(mock.newBuilder().build()).thenAnswer(i -> new ItemStack(Material.STICK));
            })) {
      assertEquals(Material.STICK, output(action).getType());
      assertEquals(2, live.constructed().size());
    } finally {
      io.lumine.mythic.lib.MythicLib.plugin = oldMythic;
      net.Indyuce.mmoitems.MMOItems.plugin = oldItems;
    }
  }

  @Test
  void plainSkinCopiesModelDataAndRequestsMaterialChange() {
    appearance.when(() -> ItemSkinPreserver.hasSkinData(any())).thenReturn(false);
    var base = spy(new ItemStack(Material.STICK));
    doNothing().when(base).setType(any());
    when(items.getCreator().getItemFromPath(anyString())).thenReturn(base);
    model.when(() -> LegacyModelData.has(any())).thenReturn(true);
    model.when(() -> LegacyModelData.get(any())).thenReturn(123);
    var result = output(action);
    verify(base).setType(Material.STICK);
    model.verify(() -> LegacyModelData.set(any(), eq(123)));
    assertSame(base, result);
    model.when(() -> LegacyModelData.has(any())).thenReturn(false);
    output(action);
    model.verify(() -> LegacyModelData.set(any(), eq(123)), times(1));
  }

  @Test
  void selectedPermissionAndTypeChangesFallBackToFirstAvailablePart() {
    var second = part("second", "action", 1);
    SelectedPartsManager.set(player, "action", "second");
    assertTrue(manager.collectPartsForPlayer(player, GunType.RIFLE).contains(second));
    when(second.getPermissions()).thenReturn(List.of("denied"));
    assertTrue(manager.collectPartsForPlayer(player, GunType.RIFLE).contains(action));
    when(second.getPermissions()).thenReturn(List.of());
    when(second.getGunTypes()).thenReturn(Set.of(GunType.PISTOL));
    assertTrue(manager.collectPartsForPlayer(player, GunType.RIFLE).contains(action));
  }

  @Test
  void missingSkinProducesUnavailableOutputInsteadOfCrashing() {
    SkinLoader.clear();
    assertEquals(Material.BARRIER, output(action).getType());
  }

  @Test
  void tierWithoutDescriptionDoesNotAddExtraDescriptionSpacer() {
    when(action.hasTier()).thenReturn(true);
    when(action.getTier()).thenReturn(2);
    manager.openPartSelection(player, "action");
    // the tier line, then (no description spacer) the gunsmith's note that it is on the gun
    var lore = player.getOpenInventory().getTopInventory().getItem(0).getItemMeta().getLore();
    assertEquals(3, lore.size());
    assertEquals("", lore.get(1));
    assertEquals(Texts.line("compare.chosen"), lore.get(2));
  }

  @Test
  void rebuiltOutputWithoutPreviousMetadataReceivesFreshIdentity() {
    var prior = mock(ItemStack.class);
    var result = manager.rebuildFromParts(prior, GunType.RIFLE, List.of(action));
    assertNotNull(string(result, "gun_id"));
  }

  @Test
  void existingBaseLoreIsRetained() {
    when(items.getCreator().getItemFromPath(anyString()))
        .thenAnswer(
            i -> {
              var item = new ItemStack(Material.STICK);
              var meta = item.getItemMeta();
              meta.setLore(List.of("Existing"));
              item.setItemMeta(meta);
              return item;
            });
    assertEquals("Existing", output(action).getItemMeta().getLore().getFirst());
  }

  @Test
  void airModelHasNoMetadataAndDoesNotCopyRuntimeState() {
    when(skin.parseModel(any())).thenReturn(new ItemStack(Material.AIR));
    appearance.when(() -> ItemSkinPreserver.hasSkinData(any())).thenReturn(false);
    assertEquals(
        Material.AIR,
        manager.rebuildFromParts(named("old"), GunType.RIFLE, List.of(action)).getType());
  }

  @Test
  void metadataFreeMenuItemsAreIgnored() {
    for (var holder :
        List.of(
            new AssemblyHolder(), new TypeSelectionHolder(), new PartSelectionHolder("action"))) {
      var event = click(holder, 0, mock(ItemStack.class));
      manager.onInventoryClick(event);
      verify(event).setCancelled(true);
    }
  }

  @Test
  void cancelledTwoHandedItemBuildReturnsNoItemWithoutCopyingRuntime() {
    var oldMythic = io.lumine.mythic.lib.MythicLib.plugin;
    var oldItems = net.Indyuce.mmoitems.MMOItems.plugin;
    io.lumine.mythic.lib.MythicLib.plugin =
        mock(io.lumine.mythic.lib.MythicLib.class, RETURNS_DEEP_STUBS);
    net.Indyuce.mmoitems.MMOItems.plugin =
        mock(net.Indyuce.mmoitems.MMOItems.class, RETURNS_DEEP_STUBS);
    when(net.Indyuce.mmoitems.MMOItems.plugin.namespace()).thenReturn("mmoitems");
    when(io.lumine.mythic.lib.MythicLib.plugin.namespace()).thenReturn("mythiclib");
    when(nbtItem.hasType()).thenReturn(true);
    when(action.isTwoHanded()).thenReturn(true);
    try (var live =
        mockConstruction(
            net.Indyuce.mmoitems.api.item.mmoitem.LiveMMOItem.class,
            withSettings().defaultAnswer(RETURNS_DEEP_STUBS),
            (mock, context) -> {
              when(mock.computeStatHistory(any())).thenReturn(null);
              when(mock.newBuilder().build()).thenReturn(null);
            })) {
      assertNull(manager.rebuildFromParts(named("old"), GunType.RIFLE, List.of(action)));
    } finally {
      io.lumine.mythic.lib.MythicLib.plugin = oldMythic;
      net.Indyuce.mmoitems.MMOItems.plugin = oldItems;
    }
  }

  GunPart forged(String base, String metal, String category) {
    GunPart p = part(base + "@" + metal, category, 1);
    when(p.isForged()).thenReturn(true);
    when(p.getBaseId()).thenReturn(base);
    when(p.getMetalId()).thenReturn(metal);
    when(p.getBaseName()).thenReturn("Base " + base);
    return p;
  }

  @Test
  void barrelMaterialPitchesTheReportAndColoursTheShot() throws Exception {
    var metals = java.nio.file.Files.createTempFile("metals", ".yml");
    java.nio.file.Files.writeString(
        metals,
        "steel: {name: Steel, sound-pitch: 2, sound-volume: 0.5, flash: ffffff, sounds: [shoot ring pitch=0.5]}\n");
    new net.tfminecraft.gunsandgadgets.loader.MetalLoader().load(metals.toFile());
    try {
      var barrel = forged("long", "steel", "barrel");
      when(barrel.getSounds())
          .thenReturn(Map.of(SoundType.SHOOT, List.of(new GunPart.PartSound(List.of("bang"), null, 1.5, 1))));
      when(barrel.getSmokeCone()).thenReturn(0.5);
      when(action.getIgnition()).thenReturn("flint");
      var gun = output(barrel, action);
      assertEquals("bang|3|0.5;ring|1|0.5", string(gun, "shoot_sounds"));
      assertTrue(string(gun, "shoot_fx").contains("ignition=flint;"));
      assertTrue(string(gun, "shoot_fx").contains("flash=ffffff;"));
      assertNull(string(gun, "reload_sounds"));
    } finally {
      net.tfminecraft.gunsandgadgets.loader.MetalLoader.clear();
      java.nio.file.Files.deleteIfExists(metals);
    }
  }

  @Test
  void forgedPartsAreOneChoiceWhoseMaterialIsPickedNext() throws Exception {
    var metals = java.nio.file.Files.createTempFile("metals", ".yml");
    java.nio.file.Files.writeString(
        metals, "iron: {name: Iron, description: [\"Crude metal\"]}\nsteel: {name: Steel}\n");
    new net.tfminecraft.gunsandgadgets.loader.MetalLoader().load(metals.toFile());
    try {
      var iron = forged("heavy", "iron", "action");
      when(iron.getBaseLore()).thenReturn(List.of("Old design"));
      forged("heavy", "steel", "action");
      var locked = forged("heavy", "mythril", "action");
      when(locked.getMaterialPermission()).thenReturn("professions.mythril_smith");
      var plug = MockBukkit.createMockPlugin();
      player.addAttachment(plug, "professions.iron_smith", true);
      when(iron.getMaterialPermission()).thenReturn("professions.iron_smith");
      forged("light", "copper", "action");
      manager.openPartSelection(player, "action");
      var top = player.getOpenInventory().getTopInventory();
      assertEquals("flintlock", string(top.getItem(0), "part_id"));
      var heavy = top.getItem(1);
      assertEquals("heavy", string(heavy, "forge_base"));
      assertNull(string(heavy, "part_id"));
      assertEquals("Base heavy", heavy.getItemMeta().getDisplayName());
      assertEquals("Old design", heavy.getItemMeta().getLore().getFirst());
      assertEquals(Texts.click("menu.click.material"), heavy.getItemMeta().getLore().getLast());
      var light = top.getItem(2);
      assertEquals("light", string(light, "forge_base"));
      assertEquals(Texts.line("compare.title"), light.getItemMeta().getLore().getFirst());
      assertNull(top.getItem(3));

      // Choosing the part opens its materials: only those the player may forge.
      manager.onInventoryClick(click(new PartSelectionHolder("action"), 1, heavy));
      top = player.getOpenInventory().getTopInventory();
      var holder = assertInstanceOf(MetalSelectionHolder.class, top.getHolder());
      assertEquals("action", holder.getPartId());
      assertEquals("heavy", holder.getBaseId());
      assertNull(holder.getInventory());
      assertEquals("heavy@iron", string(top.getItem(0), "part_id"));
      assertTrue(top.getItem(0).getItemMeta().getLore().stream().noneMatch(l -> l.startsWith("Iron§7: ")));
      assertEquals("heavy@steel", string(top.getItem(1), "part_id"));
      assertNull(top.getItem(2));
      assertEquals(Material.ARROW, top.getItem(8).getType());

      // Picking a material selects that variant and returns to the assembly.
      manager.onInventoryClick(click(holder, 1, top.getItem(1)));
      assertEquals("heavy@steel", SelectedPartsManager.get(player, "action"));
      assertInstanceOf(AssemblyHolder.class, player.getOpenInventory().getTopInventory().getHolder());
      // A material without a description, and one missing from metals.yml, still list.
      manager.openMetalSelection(player, "action", "light");
      assertEquals("light@copper", string(player.getOpenInventory().getTopInventory().getItem(0), "part_id"));

      // Back returns to the part list; empty clicks are ignored.
      manager.onInventoryClick(click(holder, 8, button("back")));
      assertInstanceOf(PartSelectionHolder.class, player.getOpenInventory().getTopInventory().getHolder());
      manager.onInventoryClick(click(holder, 0, null));
      var bare = mock(ItemStack.class);
      manager.onInventoryClick(click(holder, 0, bare));
      manager.onInventoryClick(click(holder, 0, named("unknown")));
      assertInstanceOf(PartSelectionHolder.class, player.getOpenInventory().getTopInventory().getHolder());
    } finally {
      net.tfminecraft.gunsandgadgets.loader.MetalLoader.clear();
      java.nio.file.Files.deleteIfExists(metals);
    }
  }

  List<String> plainLore(ItemStack item) {
    return item.getItemMeta().getLore().stream().map(l -> l.replaceAll("(?i)§[0-9a-fk-orx]", "")).toList();
  }

  @Test
  void theGunsmithShowsHowEachChoiceWouldChangeTheGun() throws Exception {
    var ammo = java.nio.file.Files.createTempFile("ammo", ".yml");
    java.nio.file.Files.writeString(ammo, "plain: {stats: [damage 5]}\nweak: {amount: 2, stats: [damage 1]}\n");
    new AmmunitionLoader().load(ammo.toFile());
    var barrel = forged("long", "steel", "barrel");
    when(barrel.getCalibers()).thenReturn(List.of("plain"));
    part("single", "chamber", 2);
    var proof = forged("proof", "steel", "chamber");
    when(proof.getAmmoFilter()).thenReturn(GunPart.AmmoFilter.POWERED);
    var quick = forged("quick", "iron", "chamber");
    when(quick.getStats()).thenReturn(Map.of(Stats.RELOAD, 4.0));
    manager.openPartSelection(player, "chamber");
    var top = player.getOpenInventory().getTopInventory();
    assertTrue(plainLore(top.getItem(0)).contains("On your gun now"));
    // a proofed chamber can't take the barrel's plain shot
    var proofLore = plainLore(top.getItem(1));
    assertTrue(proofLore.contains("On your gun:"), proofLore.toString());
    assertTrue(proofLore.contains("No shot fits it with your other parts"));
    assertTrue(proofLore.contains("■ Loads powered shot only"));
    // a quicker chamber shows the reload before and after
    assertTrue(plainLore(top.getItem(2)).contains("■ Reload: 3 s → 2.4 s"), plainLore(top.getItem(2)).toString());
    // the material screen lists each variant's facts and change too
    manager.openMetalSelection(player, "chamber", "proof");
    var steel = plainLore(player.getOpenInventory().getTopInventory().getItem(0));
    assertTrue(steel.contains("■ Loads powered shot only"));
    assertTrue(steel.contains("No shot fits it with your other parts"));
    // the strongest shot hits hardest with its pellets together; unknown keys are skipped
    assertNull(InventoryManager.strongestShot(List.of("missing"), 0));
    assertEquals("plain", InventoryManager.strongestShot(List.of("weak", "missing", "plain", "weak"), 0).getKey());
    // the gun's flat damage lands on every pellet: 2 × (5 + 1) beats 5 + 5
    assertEquals("weak", InventoryManager.strongestShot(List.of("plain", "weak"), 5).getKey());
    // a barrel whose shot is unknown loads nothing
    var odd = forged("odd", "steel", "barrel");
    when(odd.getCalibers()).thenReturn(List.of("missing"));
    manager.openPartSelection(player, "barrel");
    var barrels = player.getOpenInventory().getTopInventory();
    assertTrue(plainLore(barrels.getItem(1)).contains("No shot fits it with your other parts"), plainLore(barrels.getItem(1)).toString());
  }

  @Test
  void thePartListShowsAForgedPartInTheMaterialOfThePartNowInItsSlot() {
    fitted("grip", "oak", "leather", "stock"); // on the gun now
    // another oak stock: its leather one, else its first oak one
    fitted("saddle", "oak", "wool", "stock");
    var saddle = fitted("saddle", "oak", "leather", "stock");
    when(saddle.getStats()).thenReturn(Map.of(Stats.ACCURACY, 3.0));
    var pad = fitted("pad", "oak", "wool", "stock");
    when(pad.getStats()).thenReturn(Map.of(Stats.ACCURACY, 5.0));
    fitted("pad", "oak", "fur", "stock");
    // no oak: maplewood, the reference wood, else the first wood
    forged("cheek", "barkwood", "stock");
    var maple = forged("cheek", "maplewood", "stock");
    when(maple.getStats()).thenReturn(Map.of(Stats.ACCURACY, 2.0));
    forged("cheek", "demonwood", "stock");
    var elder = forged("plain", "elderwood", "stock");
    when(elder.getStats()).thenReturn(Map.of(Stats.ACCURACY, 4.0));
    forged("plain", "demonwood", "stock");
    manager.openPartSelection(player, "stock");
    var top = player.getOpenInventory().getTopInventory();
    assertTrue(plainLore(top.getItem(0)).contains("On your gun now"));
    assertTrue(plainLore(top.getItem(1)).contains("■ Spread: 25° → 11.5°"), plainLore(top.getItem(1)).toString());
    assertTrue(plainLore(top.getItem(2)).contains("■ Spread: 25° → 2.5°"), plainLore(top.getItem(2)).toString());
    assertTrue(plainLore(top.getItem(3)).contains("■ Spread: 25° → 16°"), plainLore(top.getItem(3)).toString());
    assertTrue(plainLore(top.getItem(4)).contains("■ Spread: 25° → 7°"), plainLore(top.getItem(4)).toString());
    // a fitted part's material button lists its facts and how good quality would change the gun
    when(pad.getAmmoFilter()).thenReturn(GunPart.AmmoFilter.PLAIN);
    manager.openMetalSelection(player, "stock", "pad");
    var oak = plainLore(player.getOpenInventory().getTopInventory().getItem(0));
    assertTrue(oak.contains("■ Loads plain shot only"), oak.toString());
    assertTrue(oak.contains("On your gun, wool:"), oak.toString()); // no metals.yml: the fitting is named by its id
  }

  GunPart fitted(String base, String metal, String fitting, String category) {
    GunPart p = part(base + "@" + metal + "+" + fitting, category, 1);
    when(p.isForged()).thenReturn(true);
    when(p.getBaseId()).thenReturn(base);
    when(p.getMetalId()).thenReturn(metal);
    when(p.getFittingId()).thenReturn(fitting);
    when(p.getBaseName()).thenReturn("Base " + base);
    return p;
  }

  @Test
  void fittedPartsPickTheMaterialThenTheFitting() throws Exception {
    var metals = java.nio.file.Files.createTempFile("metals", ".yml");
    java.nio.file.Files.writeString(
        metals,
        """
oak: {name: Oak, kind: wood, description: ["Light wood"]}
ash: {name: Ash, kind: wood}
leather: {kind: animal, type: leather, tier: 1}
rare_leather: {kind: animal, type: leather, tier: 2}
wool: {kind: animal, type: wool, tier: 1}
rare_wool: {kind: animal, type: wool, tier: 2}
fur: {kind: animal, tier: 1}
""");
    new net.tfminecraft.gunsandgadgets.loader.MetalLoader().load(metals.toFile());
    try {
      // The plain oak variant only serves old guns: never offered, never the default.
      var plain = forged("saddle", "oak", "stock");
      when(plain.isLegacy()).thenReturn(true);
      when(plain.isEnabledForCrafting()).thenReturn(false);
      when(plain.getName()).thenReturn("Oak Saddle");
      when(plain.getTendencies()).thenReturn(new LinkedHashMap<>(Map.of(Stats.ACCURACY, 2.0)));
      when(plain.getCost()).thenReturn(Map.of("v.stick", 2));
      var oakLeather = fitted("saddle", "oak", "leather", "stock");
      when(oakLeather.getCost()).thenReturn(Map.of("v.stick", 2, "m.materials.leather", 2));
      fitted("saddle", "oak", "rare_leather", "stock");
      fitted("saddle", "oak", "wool", "stock");
      fitted("saddle", "oak", "rare_wool", "stock");
      fitted("saddle", "oak", "silk", "stock"); // a fitting missing from metals.yml
      fitted("saddle", "ash", "leather", "stock");
      fitted("saddle", "ash", "fur", "stock"); // a fitting without a type is named by its id
      fitted("saddle", "birch", "leather", "stock"); // a material missing from metals.yml

      manager.openMetalSelection(player, "stock", "saddle");
      var top = player.getOpenInventory().getTopInventory();
      var oak = top.getItem(0);
      assertEquals("oak", string(oak, "forge_metal"));
      assertNull(string(oak, "part_id"));
      assertEquals("Oak Saddle", oak.getItemMeta().getDisplayName());
      assertEquals("Light wood", oak.getItemMeta().getLore().getFirst());
      assertEquals(Texts.click("menu.click.fitting"), oak.getItemMeta().getLore().getLast());
      // how good quality would change the gun, and what it takes besides the fitting
      assertTrue(oak.getItemMeta().getLore().contains(Texts.line("compare.title-quality", "quality", "good quality")));
      assertTrue(oak.getItemMeta().getLore().contains(Texts.line("menu.fitted-with", "types", "leather, wool or silk")));
      assertTrue(oak.getItemMeta().getLore().contains(Texts.line("materials.line", "item", "Leather, wool or silk", "amount", 2)));
      Cache.requireInput = false; // a server without crafting costs lists no inputs
      manager.openMetalSelection(player, "stock", "saddle");
      assertFalse(player.getOpenInventory().getTopInventory().getItem(0).getItemMeta().getLore()
          .contains(Texts.line("materials.line", "item", "Leather, wool or silk", "amount", 2)));
      Cache.requireInput = true;
      manager.openMetalSelection(player, "stock", "saddle");
      var ash = top.getItem(1);
      // without a plain variant the amount is left out
      assertTrue(ash.getItemMeta().getLore().contains(Texts.line("materials.line-no-amount", "item", "Leather or fur")));
      assertEquals("Base saddle", ash.getItemMeta().getDisplayName()); // no plain ash variant
      // no good quality in ash: the heading names the fitting it shows
      assertTrue(Said.plain(ash.getItemMeta().getLore().getFirst()).startsWith("On your gun, "));
      assertFalse(ash.getItemMeta().getLore().getFirst().contains("good quality"));
      assertTrue(ash.getItemMeta().getLore().contains(Texts.line("menu.fitted-with", "types", "leather or fur")));
      // one type alone needs no "or"
      assertEquals("leather", InventoryManager.fittingTypes(List.of(PartLoader.getByString("saddle@birch+leather"))));
      assertEquals("birch", string(top.getItem(2), "forge_metal"));
      assertNull(top.getItem(3));
      assertEquals(Material.ARROW, top.getItem(8).getType());

      // A material opens its fittings: a row per kind, a new row when the quality starts again.
      var metalHolder = new MetalSelectionHolder("stock", "saddle");
      manager.onInventoryClick(click(metalHolder, 0, oak));
      top = player.getOpenInventory().getTopInventory();
      var holder = assertInstanceOf(FittingSelectionHolder.class, top.getHolder());
      assertEquals("stock", holder.getPartId());
      assertEquals("saddle", holder.getBaseId());
      assertEquals("oak", holder.getMetalId());
      assertNull(holder.getInventory());
      assertEquals(27, top.getSize()); // the back button fits in the last row
      assertEquals("saddle@oak+leather", string(top.getItem(0), "part_id"));
      assertEquals("saddle@oak+rare_leather", string(top.getItem(1), "part_id"));
      assertNull(top.getItem(2));
      assertEquals("saddle@oak+wool", string(top.getItem(9), "part_id"));
      assertEquals("saddle@oak+rare_wool", string(top.getItem(10), "part_id"));
      assertEquals("saddle@oak+silk", string(top.getItem(18), "part_id"));
      assertEquals(Material.ARROW, top.getItem(26).getType());

      // Picking a fitting selects that variant and returns to the assembly.
      manager.onInventoryClick(click(holder, 10, top.getItem(10)));
      assertEquals("saddle@oak+rare_wool", SelectedPartsManager.get(player, "stock"));
      assertInstanceOf(AssemblyHolder.class, player.getOpenInventory().getTopInventory().getHolder());

      // Back returns to the materials; empty clicks are ignored.
      manager.onInventoryClick(click(holder, 26, button("back")));
      assertInstanceOf(MetalSelectionHolder.class, player.getOpenInventory().getTopInventory().getHolder());
      manager.openFittingSelection(player, "stock", "saddle", "oak");
      manager.onInventoryClick(click(holder, 0, null));
      manager.onInventoryClick(click(holder, 0, mock(ItemStack.class)));
      assertInstanceOf(FittingSelectionHolder.class, player.getOpenInventory().getTopInventory().getHolder());

      // A material with no fittings shows only the back button.
      manager.openFittingSelection(player, "stock", "saddle", "pine");
      top = player.getOpenInventory().getTopInventory();
      assertEquals(9, top.getSize());
      assertEquals(Material.ARROW, top.getItem(8).getType());

      // Wide qualities wrap at nine; rows that would not fit are laid out one after another.
      var wide = new ArrayList<GunPart>();
      for (int t = 1; t <= 10; t++) {
        java.nio.file.Files.writeString(metals, "f" + t + ": {kind: animal, tier: " + t + "}\n",
            java.nio.file.StandardOpenOption.APPEND);
      }
      new net.tfminecraft.gunsandgadgets.loader.MetalLoader().load(metals.toFile());
      for (int t = 1; t <= 10; t++) {
        var f = mock(GunPart.class);
        when(f.getFittingId()).thenReturn("f" + t);
        wide.add(f);
      }
      assertEquals(9, InventoryManager.fittingSlots(wide).get(9));
      for (int r = 0; r < 7; r++) {
        fitted("tall", "oak", "row" + r, "stock");
      }
      manager.openFittingSelection(player, "stock", "tall", "oak");
      top = player.getOpenInventory().getTopInventory();
      assertEquals(9, top.getSize()); // seven one-fitting rows don't fit: every fitting stays reachable
      for (int r = 0; r < 7; r++) {
        assertEquals("tall@oak+row" + r, string(top.getItem(r), "part_id"));
      }
      assertEquals(Material.ARROW, top.getItem(8).getType());
      // more fittings than a menu holds: the last slot stays the back button
      for (int r = 0; r < 54; r++) {
        fitted("huge", "oak", "x" + r, "stock");
      }
      manager.openFittingSelection(player, "stock", "huge", "oak");
      top = player.getOpenInventory().getTopInventory();
      assertEquals(54, top.getSize());
      assertEquals("huge@oak+x52", string(top.getItem(52), "part_id"));
      assertEquals(Material.ARROW, top.getItem(53).getType());
    } finally {
      net.tfminecraft.gunsandgadgets.loader.MetalLoader.clear();
      java.nio.file.Files.deleteIfExists(metals);
    }
  }

  @Test
  void partsThatLeaveNoShotToLoadAreRefused() {
    var barrel = part("long", "barrel", 2);
    var chamber = part("proof", "chamber", 3);
    var config = new YamlConfiguration();
    AmmunitionLoader.get()
        .put("ball", new net.tfminecraft.gunsandgadgets.guns.ammunition.Ammunition("ball", config));
    // A plain-shot barrel with a powered-shot-only chamber: nothing to load, so no gun.
    when(barrel.getCalibers()).thenReturn(List.of("ball"));
    when(chamber.getAmmoFilter()).thenReturn(GunPart.AmmoFilter.POWERED);
    var refused = output(action, barrel, chamber);
    assertEquals(Material.BARRIER, refused.getType());
    assertEquals(Texts.line("menu.no-gun"), refused.getItemMeta().getDisplayName());
    // A filter alone, and an override filtered down to nothing, are refused too.
    when(barrel.getCalibers()).thenReturn(List.of());
    assertEquals(Material.BARRIER, output(action, barrel, chamber).getType());
    when(action.getCaliberOverrides()).thenReturn(List.of("ball"));
    assertEquals(Material.BARRIER, output(action, chamber).getType());
    // A forged barrel whose shot family matched no ammunition is refused as well.
    when(action.getCaliberOverrides()).thenReturn(null);
    when(chamber.getAmmoFilter()).thenReturn(null);
    when(barrel.declaresAmmoFamily()).thenReturn(true);
    assertEquals(Material.BARRIER, output(action, barrel, chamber).getType());
    when(barrel.declaresAmmoFamily()).thenReturn(false);
    // Parts that declare no shot at all still build a gun, as before.
    when(action.getCaliberOverrides()).thenReturn(null);
    when(chamber.getAmmoFilter()).thenReturn(null);
    assertEquals(Material.STICK, output(action, barrel, chamber).getType());
  }

  @Test
  void ammoFiltersKeepOnlyPoweredOrPlainShot() {
    var barrel = part("long", "barrel", 2);
    var chamber = part("proof", "chamber", 3);
    var config = new YamlConfiguration();
    for (String key : List.of("ball", "ball_powered")) {
      AmmunitionLoader.get()
          .put(key, new net.tfminecraft.gunsandgadgets.guns.ammunition.Ammunition(key, config));
    }
    when(barrel.getCalibers()).thenReturn(List.of("ball", "ball_powered", "unknown"));
    when(chamber.getAmmoFilter()).thenReturn(GunPart.AmmoFilter.POWERED);
    assertEquals("ball_powered;unknown", string(output(action, barrel, chamber), "calibers"));
    when(chamber.getAmmoFilter()).thenReturn(GunPart.AmmoFilter.PLAIN);
    assertEquals("ball;unknown", string(output(action, barrel, chamber), "calibers"));
    // A filter also narrows a legacy override.
    when(action.getCaliberOverrides()).thenReturn(List.of("ball_powered", "ball"));
    assertEquals("ball", string(output(barrel, action, chamber), "calibers"));
  }
}
