package net.tfminecraft.gunsandgadgets.shooter;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.*;
import java.util.*;
import java.util.function.Predicate;
import net.tfminecraft.gunsandgadgets.GunsAndGadgets;
import net.tfminecraft.gunsandgadgets.attributes.AttributeReader;
import net.tfminecraft.gunsandgadgets.cache.Cache;
import net.tfminecraft.gunsandgadgets.guns.ammunition.Ammunition;
import net.tfminecraft.gunsandgadgets.guns.data.*;
import net.tfminecraft.gunsandgadgets.guns.parts.GunPart;
import net.tfminecraft.gunsandgadgets.loader.PartLoader;
import net.tfminecraft.gunsandgadgets.util.*;
import net.tfminecraft.vehicleframework.util.LightEffect;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.*;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.*;
import org.mockito.*;

class ProjectileShooterTest {
  @Test
  void onlyCoreTrainingTargetsReceiveHeadshotsAndPierceOverflow() {
    Mannequin target = mock(Mannequin.class);
    when(target.getBoundingBox()).thenReturn(new BoundingBox(0, 0, 0, 1, 2, 1));
    Location head = new Location(null, 0, 1.5, 0);
    var owner = mock(org.bukkit.plugin.Plugin.class);
    var value = new org.bukkit.metadata.FixedMetadataValue(owner, 20.0);
    var expired = mock(org.bukkit.metadata.MetadataValue.class);
    when(target.getMetadata("tfmccore_training_reduction")).thenReturn(List.of(expired, value));
    when(owner.getName()).thenReturn("Other");
    assertFalse(ProjectileShooter.isHeadshot(target, head));
    when(owner.getName()).thenReturn("TFMCCore");
    assertTrue(ProjectileShooter.isHeadshot(target, head));
    assertFalse(ProjectileShooter.isHeadshot(target, head.subtract(0, .01, 0)));
    assertEquals(20, ProjectileShooter.damageReduction.applyAsDouble(target));
  }

  ServerMock server;
  GunsAndGadgets plugin;
  Player player;
  World world;
  ItemStack gun;
  MockedStatic<GunsAndGadgets> plugins;
  MockedStatic<AttributeReader> attributes;
  MockedStatic<SoundPlayer> sounds;
  MockedStatic<ImpactVfx> impacts;
  MockedConstruction<LightEffect> lights;
  MockedStatic<io.lumine.mythic.lib.api.stat.provider.StatProvider> providers;
  io.lumine.mythic.lib.MythicLib previousMythic;
  io.lumine.mythic.lib.MythicLib mythic;
  boolean oldBlockDamage;
  String oldRocketSound;
  double oldHeadshot;
  double oldFalloffStart;
  double oldFalloffMin;

  @BeforeEach
  void setup() {
    server = MockBukkit.mock();
    plugin = mock(GunsAndGadgets.class);
    when(plugin.namespace()).thenReturn("gunsandgadgets");
    when(plugin.isEnabled()).thenReturn(true);
    plugins = mockStatic(GunsAndGadgets.class);
    plugins.when(GunsAndGadgets::getInstance).thenReturn(plugin);
    attributes = mockStatic(AttributeReader.class);
    sounds = mockStatic(SoundPlayer.class);
    impacts = mockStatic(ImpactVfx.class);
    impacts
        .when(() -> ImpactVfx.onBlockSurface(any(), any(), any()))
        .thenAnswer(i -> i.getArgument(0));
    lights = mockConstruction(LightEffect.class);
    previousMythic = io.lumine.mythic.lib.MythicLib.plugin;
    mythic = mock(io.lumine.mythic.lib.MythicLib.class, RETURNS_DEEP_STUBS);
    io.lumine.mythic.lib.MythicLib.plugin = mythic;
    providers = mockStatic(io.lumine.mythic.lib.api.stat.provider.StatProvider.class);
    world = mock(World.class);
    player = mock(Player.class);
    when(player.getWorld()).thenReturn(world);
    when(player.getLocation()).thenAnswer(i -> new Location(world, 0, 0, 0));
    when(player.getEyeLocation()).thenAnswer(i -> new Location(world, 0, 1.6, 0));
    attributes.when(() -> AttributeReader.getAccuracyMultFromAttributes(player)).thenReturn(1.0);
    when(world.getBlockAt(anyInt(), anyInt(), anyInt()))
        .thenAnswer(
            i ->
                block(
                    Material.AIR,
                    i.getArgument(0),
                    i.getArgument(1),
                    i.getArgument(2),
                    true,
                    List.of()));
    when(world.getBlockAt(any(Location.class)))
        .thenAnswer(
            i -> {
              Location l = i.getArgument(0);
              return world.getBlockAt(l.getBlockX(), l.getBlockY(), l.getBlockZ());
            });
    gun = new ItemStack(Material.STICK);
    put("skin_id", "rifle");
    putInt("stat_value_accuracy", 30);
    putInt("stat_value_damage", 10);
    oldBlockDamage = Cache.blockDamage;
    oldRocketSound = Cache.rocketSound;
    oldHeadshot = Cache.headshotMultiplier;
    oldFalloffStart = Cache.falloffStartDistance;
    oldFalloffMin = Cache.falloffMinMultiplier;
    Cache.blockDamage = false;
    Cache.rocketSound = "rocket";
  }

  @AfterEach
  void close() {
    server.getScheduler().cancelTasks(plugin);
    lights.close();
    providers.close();
    io.lumine.mythic.lib.MythicLib.plugin = previousMythic;
    impacts.close();
    sounds.close();
    attributes.close();
    plugins.close();
    Cache.blockDamage = oldBlockDamage;
    Cache.rocketSound = oldRocketSound;
    Cache.headshotMultiplier = oldHeadshot;
    Cache.falloffStartDistance = oldFalloffStart;
    Cache.falloffMinMultiplier = oldFalloffMin;
    MockBukkit.unmock();
  }

  void put(String name, String value) {
    var m = gun.getItemMeta();
    m.getPersistentDataContainer()
        .set(new NamespacedKey(plugin, name), PersistentDataType.STRING, value);
    gun.setItemMeta(m);
  }

  void putInt(String name, int value) {
    var m = gun.getItemMeta();
    m.getPersistentDataContainer()
        .set(new NamespacedKey(plugin, name), PersistentDataType.INTEGER, value);
    gun.setItemMeta(m);
  }

  Ammunition ammo(String... options) {
    var c = new YamlConfiguration();
    c.set("options", List.of(options));
    return new Ammunition("test", c);
  }

  void terrain(Block b) {
    when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(b);
  }

  Block block(Material type, int x, int y, int z, boolean passable, List<BoundingBox> boxes) {
    var b = mock(Block.class);
    when(b.getType()).thenReturn(type);
    when(b.isPassable()).thenReturn(passable);
    when(b.getLocation()).thenReturn(new Location(world, x, y, z));
    var shape = mock(VoxelShape.class);
    when(shape.getBoundingBoxes()).thenReturn(boxes);
    when(b.getCollisionShape()).thenReturn(shape);
    return b;
  }

  Object call(String name, Class<?>[] types, Object... args) throws Exception {
    var method = ProjectileShooter.class.getDeclaredMethod(name, types);
    method.setAccessible(true);
    try {
      return method.invoke(null, args);
    } catch (InvocationTargetException e) {
      if (e.getCause() instanceof Exception ex) throw ex;
      throw e;
    }
  }

  boolean hits(Ammunition ammo, int ticks) throws Exception {
    return hitsFrom(ammo, ticks, new Location(world, 0, 0, 0), 100.0);
  }

  boolean hitsFrom(Ammunition ammo, int ticks, Location muzzle, double maxDistance)
      throws Exception {
    return hitsFrom(ammo, ticks, muzzle, maxDistance, null);
  }

  boolean hitsFrom(
      Ammunition ammo,
      int ticks,
      Location muzzle,
      double maxDistance,
      net.tfminecraft.vehicleframework.vehicles.ActiveVehicle ownVehicle)
      throws Exception {
    return (boolean)
        call(
            "handleHits",
            new Class<?>[] {
              Player.class,
              Ammunition.class,
              Location.class,
              double.class,
              double.class,
              net.tfminecraft.vehicleframework.vehicles.ActiveVehicle.class,
              Location.class,
              Location.class,
              double.class,
              double.class,
              int.class
            },
            player,
            ammo,
            muzzle,
            maxDistance,
            Cache.falloffStartDistance,
            ownVehicle,
            new Location(world, 0, 0, 0),
            new Location(world, 0, 0, 2),
            10.0,
            20,
            ticks);
  }

  @Test
  void aimedAsksTheGunManagerWhenThereIsOne() {
    assertFalse(ProjectileShooter.aimed(player));
    var guns = mock(net.tfminecraft.gunsandgadgets.manager.GunManager.class, RETURNS_DEEP_STUBS);
    when(plugin.getGunManager()).thenReturn(guns);
    assertFalse(ProjectileShooter.aimed(player));
    when(guns.getAiming().isAiming(player)).thenReturn(true);
    assertTrue(ProjectileShooter.aimed(player));
  }

  @Test
  void invalidGunInputsDoNotScheduleShots() {
    new ProjectileShooter();
    ProjectileShooter.shoot(player, null, ammo());
    ProjectileShooter.shoot(player, mock(ItemStack.class), ammo());
    ProjectileShooter.shootBullet(player, null, ammo());
    ProjectileShooter.shootBullet(player, mock(ItemStack.class), ammo());
    verifyNoInteractions(world);
  }

  @Test
  void standardShotProducesSmokeAndThreeTimedLights() {
    ProjectileShooter.shoot(player, gun, ammo());
    server.getScheduler().performTicks(5);
    assertEquals(3, lights.constructed().size());
    verify(lights.constructed().get(0)).createTemporaryLight(any(), eq(10));
    verify(lights.constructed().get(1)).createTemporaryLight(any(), eq(15));
    verify(lights.constructed().get(2)).createTemporaryLight(any(), eq(8));
    verify(world, times(20))
        .spawnParticle(
            eq(Particle.CAMPFIRE_COSY_SMOKE),
            any(Location.class),
            eq(0),
            anyDouble(),
            anyDouble(),
            anyDouble(),
            anyDouble());
  }

  @Test
  void stampedLookAddsIgnitionBackblastFlashAndTrail() {
    put("shoot_fx", "ignition=flint;smoke=0.5;cone=0.4;backblast=true;flash=ffb35a;trail=9a9a9a;");
    ProjectileShooter.shoot(player, gun, ammo());
    server.getScheduler().performTicks(5);
    verify(world, times(20))
        .spawnParticle(eq(Particle.CAMPFIRE_COSY_SMOKE), any(Location.class), eq(0), anyDouble(), anyDouble(), anyDouble(), anyDouble());
    verify(world).spawnParticle(eq(Particle.CRIT), any(Location.class), eq(8), anyDouble(), anyDouble(), anyDouble(), anyDouble());
    verify(world, atLeastOnce())
        .spawnParticle(eq(Particle.DUST), any(Location.class), anyInt(), anyDouble(), anyDouble(), anyDouble(), anyDouble(), any(Particle.DustOptions.class), eq(true));
  }

  @Test
  void ammunitionCanSuppressBothMuzzleEffects() {
    ProjectileShooter.shoot(player, gun, ammo("SMOKELESS", "NO_LIGHT"));
    server.getScheduler().performTicks(2);
    assertTrue(lights.constructed().isEmpty());
    verify(world, never())
        .spawnParticle(
            eq(Particle.CAMPFIRE_COSY_SMOKE),
            any(Location.class),
            anyInt(),
            anyDouble(),
            anyDouble(),
            anyDouble(),
            anyDouble());
  }

  @Test
  void legacySteamlockSkinsSuppressMuzzleEffects() {
    for (String skin : List.of("rifle_steamlock", "pistol_steamlock")) {
      put("skin_id", skin);
      ProjectileShooter.shoot(player, gun, ammo());
    }
    assertTrue(lights.constructed().isEmpty());
  }

  @Test
  void stampedPartOptionsSuppressMuzzleEffects() {
    var part = mock(GunPart.class);
    when(part.hasOption(any())).thenReturn(true);
    PartLoader.get().put("silenced", part);
    try {
      new GunCraftProvenance(
              Arrays.asList(null, new GGCraftPart("missing", 0), new GGCraftPart("silenced", 1)), 1)
          .applyTo(gun);
      ProjectileShooter.shoot(player, gun, ammo());
      assertTrue(lights.constructed().isEmpty());
    } finally {
      PartLoader.get().remove("silenced");
    }
  }

  @Test
  void malformedAndUnsuppressedProvenanceFallBackToMuzzleEffects() {
    put("gg_craft_parts", "{broken");
    ProjectileShooter.shoot(player, gun, ammo());
    new GunCraftProvenance(List.of(new GGCraftPart("missing", 0)), 0).applyTo(gun);
    ProjectileShooter.shoot(player, gun, ammo());
    assertEquals(2, lights.constructed().size());
  }

  @Test
  void configuredRangeStopsProjectileAfterFirstTick() {
    putInt("stat_value_range", 1);
    ProjectileShooter.shootBullet(player, gun, ammo());
    server.getScheduler().performTicks(1);
    int calls = mockingDetails(world).getInvocations().size();
    server.getScheduler().performTicks(5);
    assertEquals(calls, mockingDetails(world).getInvocations().size());
  }

  @Test
  void projectileCountUsesConfiguredPellets() {
    var config = new YamlConfiguration();
    config.set("amount", 3);
    putInt("stat_value_range", 1);
    ProjectileShooter.shootBullet(player, gun, new Ammunition("buckshot", config));
    server.getScheduler().performTicks(2);
    verify(world, times(3)).rayTraceEntities(any(), any(), anyDouble(), eq(.4), any());
  }

  @Test
  void airAndPassableBlocksDoNotStopProjectiles() throws Exception {
    assertFalse(hits(ammo(), 1));
    terrain(block(Material.GRASS_BLOCK, 0, 0, 0, true, List.of()));
    assertFalse(hits(ammo(), 1));
  }

  @Test
  void glassAndLeavesAllowBulletsThrough() throws Exception {
    for (Material type : List.of(Material.GLASS, Material.OAK_LEAVES)) {
      terrain(block(type, 0, 0, 0, false, List.of(new BoundingBox(0, 0, 0, 1, 1, 1))));
      assertFalse(hits(ammo(), 1));
    }
    verify(world, atLeastOnce())
        .playSound(any(Location.class), eq(Sound.BLOCK_GLASS_BREAK), eq(.8f), eq(1.2f));
  }

  @Test
  void solidCollisionStopsBulletAndEmitsImpact() throws Exception {
    terrain(block(Material.STONE, 0, 0, 0, false, List.of(new BoundingBox(0, 0, 0, 1, 1, 1))));
    assertTrue(hits(ammo(), 1));
    verify(world).playSound(any(Location.class), eq(Sound.BLOCK_STONE_BREAK), eq(1f), eq(2f));
  }

  @Test
  void emptyOrNonIntersectingCollisionShapesDoNotStopBullet() throws Exception {
    for (var boxes :
        List.of(List.<BoundingBox>of(), List.of(new BoundingBox(.5, .5, .5, 1, 1, 1)))) {
      terrain(block(Material.STONE, 0, 0, 0, false, boxes));
      assertFalse(hits(ammo(), 1));
    }
  }

  @Test
  void shooterIsNotDamagedByOwnDirectHit() throws Exception {
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 0, 1), player));
    assertFalse(hits(ammo(), 1));
    verify(player, never()).damage(anyDouble(), any(org.bukkit.damage.DamageSource.class));
  }

  @Test
  void livingNonPlayerReceivesPiercingHit() throws Exception {
    var target = mock(LivingEntity.class);
    when(target.getHealth()).thenReturn(20.0);
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 0, 1), target));
    assertTrue(hits(ammo(), 1));
    verify(target).damage(eq(10.0), any(org.bukkit.damage.DamageSource.class));
  }

  @Test
  void playerHeadshotHasDamageBonusAndBodyShotDoesNot() throws Exception {
    var target = mock(Player.class);
    when(target.getHealth()).thenReturn(20.0);
    when(target.getBoundingBox()).thenReturn(new BoundingBox(0, 0, 0, 1, 2, 1));
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 1.6, 1), target));
    assertTrue(hits(ammo(), 1));
    verify(target).damage(eq(15.0), any(org.bukkit.damage.DamageSource.class));
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, .5, 1), target));
    assertTrue(hits(ammo(), 1));
    verify(target).damage(eq(10.0), any(org.bukkit.damage.DamageSource.class));
    verify(player, times(2))
        .playSound(any(Location.class), eq(Sound.ENTITY_ARROW_HIT_PLAYER), eq(1f), eq(1f));
  }

  @Test
  void shooterStanceWidensSpread() {
    double oldSprinting = Cache.spreadSprinting;
    double oldCap = Cache.maxSpreadDegrees;
    try {
      Cache.maxSpreadDegrees = 45.0;
      var config = new YamlConfiguration();
      config.set("amount", 20);
      putInt("stat_value_range", 1);
      when(player.isOnGround()).thenReturn(true);
      when(player.isSprinting()).thenReturn(true);
      var directions = ArgumentCaptor.forClass(Vector.class);
      // Accuracy 30 gives 0.07 degrees; a 1.0 multiplier keeps every pellet within that.
      Cache.spreadSprinting = 1.0;
      ProjectileShooter.shootBullet(player, gun, new Ammunition("buckshot", config));
      server.getScheduler().performTicks(1);
      verify(world, times(20)).rayTraceEntities(any(), directions.capture(), anyDouble(), eq(.4), any());
      for (Vector d : directions.getAllValues()) {
        assertTrue(d.angle(new Vector(0, 0, 1)) < Math.toRadians(0.2));
      }
      // A huge sprint multiplier reaches the 45 degree cap, so some pellet leaves the 2 degree cone.
      server.getScheduler().cancelTasks(plugin);
      clearInvocations(world);
      Cache.spreadSprinting = 1000.0;
      ProjectileShooter.shootBullet(player, gun, new Ammunition("buckshot", config));
      server.getScheduler().performTicks(1);
      directions = ArgumentCaptor.forClass(Vector.class);
      verify(world, times(20)).rayTraceEntities(any(), directions.capture(), anyDouble(), eq(.4), any());
      double widest = 0;
      for (Vector d : directions.getAllValues()) {
        double angle = d.angle(new Vector(0, 0, 1));
        widest = Math.max(widest, angle);
        assertTrue(angle <= Math.toRadians(45 * Math.sqrt(2) + 1));
      }
      assertTrue(widest > Math.toRadians(2));
    } finally {
      Cache.spreadSprinting = oldSprinting;
      Cache.maxSpreadDegrees = oldCap;
    }
  }

  @Test
  void headshotUsesConfiguredMultiplier() throws Exception {
    Cache.headshotMultiplier = 1.25;
    var target = mock(Player.class);
    when(target.getHealth()).thenReturn(20.0);
    when(target.getBoundingBox()).thenReturn(new BoundingBox(0, 0, 0, 1, 2, 1));
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 1.6, 1), target));
    assertTrue(hits(ammo(), 1));
    verify(target).damage(eq(12.5), any(org.bukkit.damage.DamageSource.class));
  }

  @Test
  void bulletDamageFallsOffWithDistanceFromTheMuzzle() throws Exception {
    Cache.falloffStartDistance = 20;
    Cache.falloffMinMultiplier = 0.5;
    var target = mock(LivingEntity.class);
    when(target.getHealth()).thenReturn(100.0);
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 0, 1), target));
    // Hit point (0,0,1) is 61 blocks from this muzzle: 41 of the 80 falloff blocks to range 100.
    assertTrue(hitsFrom(ammo(), 1, new Location(world, 0, 0, -60), 100.0));
    var amount = ArgumentCaptor.forClass(Double.class);
    verify(target).damage(amount.capture(), any(org.bukkit.damage.DamageSource.class));
    assertEquals(10.0 * (1 - 41.0 / 80.0 * 0.5), amount.getValue(), 1e-9);
    // Within the start distance the hit keeps full damage.
    clearInvocations(target);
    assertTrue(hitsFrom(ammo(), 1, new Location(world, 0, 0, -10), 100.0));
    verify(target).damage(eq(10.0), any(org.bukkit.damage.DamageSource.class));
  }

  @Test
  void falloffDoesNotReduceRocketDamage() throws Exception {
    Cache.falloffStartDistance = 0;
    Cache.falloffMinMultiplier = 0.1;
    var near = mock(LivingEntity.class);
    when(near.getLocation()).thenReturn(new Location(world, 0, 0, 1));
    when(near.getHealth()).thenReturn(100.0);
    when(world.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
        .thenReturn(List.of(near));
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 0, 1), near));
    assertTrue(hitsFrom(ammo("ROCKET"), 20, new Location(world, 0, 0, -99), 100.0));
    // Rocket at the hit point: 10 x 2 at distance 0, unaffected by the far muzzle.
    verify(near).damage(eq(20.0), any(org.bukkit.damage.DamageSource.class));
  }

  @Test
  void falloffDoesNotReduceBulletHitsOnVehicles() throws Exception {
    Cache.falloffStartDistance = 0;
    Cache.falloffMinMultiplier = 0.1;
    MockBukkit.createMockPlugin("VehicleFramework");
    var hitbox = mock(org.bukkit.entity.Interaction.class);
    var vehicle = mock(net.tfminecraft.vehicleframework.vehicles.ActiveVehicle.class);
    var manager = mock(net.tfminecraft.vehicleframework.managers.VehicleManager.class);
    when(manager.get(hitbox)).thenReturn(vehicle);
    try (var framework = mockStatic(net.tfminecraft.vehicleframework.VehicleFramework.class)) {
      framework
          .when(net.tfminecraft.vehicleframework.VehicleFramework::getVehicleManager)
          .thenReturn(manager);
      when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
          .thenReturn(new RayTraceResult(new Vector(0, 0, 1), hitbox));
      assertTrue(hitsFrom(ammo(), 1, new Location(world, 0, 0, -99), 100.0));
      verify(vehicle).damage("PROJECTILE", 10.0);
    }
  }

  @Test
  void shootersOwnVehicleNeverStopsTheirBullets() throws Exception {
    MockBukkit.createMockPlugin("VehicleFramework");
    var ownBase = mock(org.bukkit.entity.ArmorStand.class);
    var otherBase = mock(org.bukkit.entity.ArmorStand.class);
    var own = mock(net.tfminecraft.vehicleframework.vehicles.ActiveVehicle.class);
    var other = mock(net.tfminecraft.vehicleframework.vehicles.ActiveVehicle.class);
    var manager = mock(net.tfminecraft.vehicleframework.managers.VehicleManager.class);
    when(manager.get(ownBase)).thenReturn(own);
    when(manager.get(otherBase)).thenReturn(other);
    var bystander = mock(LivingEntity.class);
    try (var framework = mockStatic(net.tfminecraft.vehicleframework.VehicleFramework.class)) {
      framework
          .when(net.tfminecraft.vehicleframework.VehicleFramework::getVehicleManager)
          .thenReturn(manager);
      var filters = new ArrayList<Predicate<Entity>>();
      when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
          .thenAnswer(
              i -> {
                filters.add(i.getArgument(4));
                return null;
              });
      assertFalse(hitsFrom(ammo(), 1, new Location(world, 0, 0, 0), 100.0, own));
      assertFalse(hitsFrom(ammo(), 1, new Location(world, 0, 0, 0), 100.0, null));
      var seated = filters.get(0);
      var onFoot = filters.get(1);
      // From inside a vehicle: its own base is skipped; other vehicles and people still stop the bullet.
      assertFalse(seated.test(ownBase));
      assertTrue(seated.test(otherBase));
      assertTrue(seated.test(bystander));
      // On foot every vehicle counts, including the one the shooter isn't in.
      assertTrue(onFoot.test(ownBase));
    }
  }

  @Test
  void killingPlayerSchedulesFourConfirmationNotes() throws Exception {
    var target = mock(Player.class);
    when(target.getHealth()).thenReturn(20.0);
    when(target.getBoundingBox()).thenReturn(new BoundingBox(0, 0, 0, 1, 2, 1));
    doAnswer(
            i -> {
              when(target.isDead()).thenReturn(true);
              return null;
            })
        .when(target)
        .damage(anyDouble(), any(org.bukkit.damage.DamageSource.class));
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 0, 1), target));
    assertTrue(hits(ammo(), 1));
    server.getScheduler().performTicks(9);
    verify(player, times(4))
        .playSound(any(Location.class), eq(Sound.ENTITY_EXPERIENCE_ORB_PICKUP), eq(1f), anyFloat());
  }

  @Test
  void rayPredicateRejectsDeadAndNonLivingEntities() throws Exception {
    hits(ammo(), 1);
    var captor = ArgumentCaptor.forClass(Predicate.class);
    verify(world).rayTraceEntities(any(), any(), anyDouble(), anyDouble(), captor.capture());
    Predicate<Entity> filter = captor.getValue();
    var live = mock(LivingEntity.class);
    assertTrue(filter.test(live));
    when(live.isDead()).thenReturn(true);
    assertFalse(filter.test(live));
    assertFalse(filter.test(mock(Entity.class)));
  }

  @Test
  void rocketCollisionExplodesAndRespectsBlockDamageSetting() throws Exception {
    terrain(block(Material.STONE, 0, 0, 0, false, List.of(new BoundingBox(0, 0, 0, 1, 1, 1))));
    assertTrue(hits(ammo("ROCKET"), 1));
    verify(world, never())
        .createExplosion(any(Location.class), anyFloat(), anyBoolean(), anyBoolean(), any());
    Cache.blockDamage = true;
    assertTrue(hits(ammo("ROCKET"), 30));
    verify(world).createExplosion(any(Location.class), eq(2f), eq(false), eq(true), eq(player));
    server.getScheduler().performTicks(5);
    assertEquals(6, lights.constructed().size());
  }

  @Test
  void rocketEntityCollisionExplodes() throws Exception {
    var target = mock(LivingEntity.class);
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 0, 1), target));
    assertTrue(hits(ammo("ROCKET"), 10));
    verify(world).playSound(any(Location.class), eq(Sound.ENTITY_GENERIC_EXPLODE), eq(8f), eq(1f));
  }

  @Test
  void entityBehindSolidWallIsNotDamaged() throws Exception {
    var target = mock(LivingEntity.class);
    when(target.getHealth()).thenReturn(20.0);
    terrain(block(Material.STONE, 0, 0, 0, false, List.of(new BoundingBox(0, 0, 0, 1, 1, 1))));
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 0, 1.8), target));
    assertTrue(hits(ammo(), 1));
    verify(target, never()).damage(anyDouble(), any(org.bukkit.damage.DamageSource.class));
  }

  @Test
  void vehicleHitboxCanBeHitByRayPredicate() throws Exception {
    MockBukkit.createMockPlugin("VehicleFramework");
    var hitbox = mock(org.bukkit.entity.ArmorStand.class);
    var vehicle = mock(net.tfminecraft.vehicleframework.vehicles.ActiveVehicle.class);
    var manager = mock(net.tfminecraft.vehicleframework.managers.VehicleManager.class);
    when(manager.get(hitbox)).thenReturn(vehicle);
    try (var framework = mockStatic(net.tfminecraft.vehicleframework.VehicleFramework.class)) {
      framework
          .when(net.tfminecraft.vehicleframework.VehicleFramework::getVehicleManager)
          .thenReturn(manager);
      when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
          .thenAnswer(
              i -> {
                Predicate<Entity> filter = i.getArgument(4);
                return filter.test(hitbox) ? new RayTraceResult(new Vector(0, 0, 1), hitbox) : null;
              });
      hits(ammo(), 1);
      verify(vehicle).damage("PROJECTILE", 10.0);
    }
  }

  @Test
  void damageSplitsBetweenDirectPiercingAndMythicAttack() {
    var target = mock(LivingEntity.class);
    when(target.getHealth()).thenReturn(100.0);
    var provider = mock(io.lumine.mythic.lib.api.stat.provider.StatProvider.class);
    List<Double> attackAmounts = new ArrayList<>();
    try (var attacks =
        mockConstruction(
            io.lumine.mythic.lib.damage.AttackMetadata.class,
            (mock, context) ->
                attackAmounts.add(
                    ((io.lumine.mythic.lib.damage.DamageMetadata) context.arguments().get(0))
                        .getDamage()))) {
      providers
          .when(
              () ->
                  io.lumine.mythic.lib.api.stat.provider.StatProvider.get(
                      player, io.lumine.mythic.lib.api.player.EquipmentSlot.MAIN_HAND, true))
          .thenReturn(provider);
      ProjectileShooter.applyDamage(player, target, 10, 0);
      ProjectileShooter.applyDamage(player, target, 10, 10);
      ProjectileShooter.applyDamage(player, target, 10, 20);
      ProjectileShooter.applyDamage(player, target, 10, -20);
      ProjectileShooter.applyDamage(player, target, 10, 40);
      // Each piercing share is registered before the normal share of the same hit.
      assertEquals(List.of(10.0, 5.0, 5.0, 10.0, 10.0, 10.0), attackAmounts);
      verify(target).damage(eq(5.0), any(org.bukkit.damage.DamageSource.class));
      verify(target, times(2)).damage(eq(10.0), any(org.bukkit.damage.DamageSource.class));
      verify(mythic.getDamage(), times(3)).registerAttack(any(), eq(false), eq(true));
      verify(mythic.getDamage(), times(3)).markAsMetadata(any());
      verify(mythic.getDamage(), times(3)).unmarkAsMetadata(target);
    }
  }

  @Test
  void overkillPiercingCanBeLethal() {
    var target = mock(LivingEntity.class);
    when(target.getHealth()).thenReturn(5.0);
    ProjectileShooter.applyDamage(player, target, 10, 20);
    verify(target).damage(eq(10.0), any(org.bukkit.damage.DamageSource.class));
  }

  @Test
  void piercePastTwentyIgnoresAShareOfDamageReduction() {
    var target = mock(LivingEntity.class);
    var previous = ProjectileShooter.damageReduction;
    try {
      ProjectileShooter.damageReduction = t -> 20.0;
      Cache.pierceOverflowFullAt = 0; // off: pierce stops at 20
      assertEquals(1.0, ProjectileShooter.overflowFactor(target, 30));
      Cache.pierceOverflowFullAt = 20;
      assertEquals(1.0, ProjectileShooter.overflowFactor(target, 20));
      // 10 over: half of the 20% is ignored, so the hit grows by 0.9 / 0.8
      assertEquals(1.125, ProjectileShooter.overflowFactor(target, 30), 1e-9);
      assertEquals(1.25, ProjectileShooter.overflowFactor(target, 60), 1e-9);
      ProjectileShooter.applyDamage(player, target, 10, 30);
      verify(target).damage(eq(11.25), any(org.bukkit.damage.DamageSource.class));
      ProjectileShooter.damageReduction = t -> 300.0; // read as at most 95%
      assertEquals(10.5, ProjectileShooter.overflowFactor(target, 30), 1e-9);
      ProjectileShooter.damageReduction = t -> -10.0;
      assertEquals(1.0, ProjectileShooter.overflowFactor(target, 30), 1e-9);
    } finally {
      ProjectileShooter.damageReduction = previous;
      Cache.pierceOverflowFullAt = 0;
    }
  }

  @Test
  void damageReductionIsReadFromMythicLibPlayersOnly() {
    var target = mock(LivingEntity.class);
    try (var data = mockStatic(io.lumine.mythic.lib.api.player.MMOPlayerData.class)) {
      data.when(() -> io.lumine.mythic.lib.api.player.MMOPlayerData.getOrNull(target)).thenReturn(null);
      assertEquals(0.0, ProjectileShooter.damageReduction.applyAsDouble(target));
      var mmo = mock(io.lumine.mythic.lib.api.player.MMOPlayerData.class, RETURNS_DEEP_STUBS);
      when(mmo.getStatMap().getStat("DAMAGE_REDUCTION")).thenReturn(15.0);
      data.when(() -> io.lumine.mythic.lib.api.player.MMOPlayerData.getOrNull(target)).thenReturn(mmo);
      assertEquals(15.0, ProjectileShooter.damageReduction.applyAsDouble(target));
    }
  }

  @Test
  void piercingDamageIsCreditedToTheShooter() {
    var target = mock(LivingEntity.class);
    ProjectileShooter.applyDamage(player, target, 10, 20);
    var source = ArgumentCaptor.forClass(org.bukkit.damage.DamageSource.class);
    verify(target).damage(eq(10.0), source.capture());
    assertSame(player, source.getValue().getCausingEntity());
    assertSame(player, source.getValue().getDirectEntity());
    assertEquals(org.bukkit.damage.DamageType.GENERIC, source.getValue().getDamageType());
  }

  @Test
  void piercingHitIsAProjectileAttackWhileItLands() {
    var target = mock(LivingEntity.class);
    var damages = mythic.getDamage();
    var marked = ArgumentCaptor.forClass(io.lumine.mythic.lib.damage.AttackMetadata.class);
    doAnswer(
            i -> {
              verify(damages).markAsMetadata(marked.capture());
              verify(damages, never()).unmarkAsMetadata(any(Entity.class));
              return true;
            })
        .when(target)
        .damage(anyDouble(), any(org.bukkit.damage.DamageSource.class));
    ProjectileShooter.applyDamage(player, target, 10, 20);
    var attack = marked.getValue();
    assertSame(target, attack.getTarget());
    assertFalse(attack instanceof io.lumine.mythic.lib.damage.MeleeAttackMetadata);
    assertEquals(10.0, attack.getDamage().getDamage());
    assertTrue(attack.getDamage().hasType(io.lumine.mythic.lib.damage.DamageType.PROJECTILE));
    verify(damages).unmarkAsMetadata(target);
  }

  @Test
  void piercingHitIsUnregisteredWhenDamageFails() {
    var target = mock(LivingEntity.class);
    doThrow(new IllegalStateException("boom"))
        .when(target)
        .damage(anyDouble(), any(org.bukkit.damage.DamageSource.class));
    assertThrows(
        IllegalStateException.class, () -> ProjectileShooter.applyDamage(player, target, 10, 20));
    verify(mythic.getDamage()).unmarkAsMetadata(target);
  }

  @Test
  void explosionScalesDamageByDistanceAndArmingTime() throws Exception {
    var near = mock(LivingEntity.class);
    when(near.getLocation()).thenReturn(new Location(world, 0, 0, 2));
    when(near.getHealth()).thenReturn(100.0);
    var far = mock(LivingEntity.class);
    when(far.getLocation()).thenReturn(new Location(world, 0, 0, 20));
    when(far.getHealth()).thenReturn(100.0);
    var otherPlayer = mock(Player.class);
    when(otherPlayer.getLocation()).thenReturn(new Location(world, 0, 0, 4));
    when(otherPlayer.getHealth()).thenReturn(100.0);
    when(player.getHealth()).thenReturn(1000.0);
    when(world.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
        .thenReturn(List.of(near, far, otherPlayer, player, mock(Entity.class)));
    call(
        "explode",
        new Class<?>[] {Player.class, Location.class, double.class, double.class, int.class, double.class},
        player,
        new Location(world, 0, 0, 0),
        10.0,
        20,
        10,
        0.0);
    verify(near).damage(eq(7.5), any(org.bukkit.damage.DamageSource.class));
    verify(far, never()).damage(anyDouble(), any(org.bukkit.damage.DamageSource.class));
    verify(otherPlayer).damage(eq(5.0), any(org.bukkit.damage.DamageSource.class));
    verify(player).damage(eq(20.0), any(org.bukkit.damage.DamageSource.class));
  }

  @Test
  void rocketBlastsGrowWithDistanceFlownAndSpareOthersPointBlank() throws Exception {
    double safe = net.tfminecraft.gunsandgadgets.cache.Cache.rocketSafeDistance;
    double min = net.tfminecraft.gunsandgadgets.cache.Cache.rocketMinMultiplier;
    double full = net.tfminecraft.gunsandgadgets.cache.Cache.rocketFullDistance;
    try {
      net.tfminecraft.gunsandgadgets.cache.Cache.rocketSafeDistance = 4;
      net.tfminecraft.gunsandgadgets.cache.Cache.rocketMinMultiplier = 0.1;
      net.tfminecraft.gunsandgadgets.cache.Cache.rocketFullDistance = 40;
      assertEquals(0.1, net.tfminecraft.gunsandgadgets.guns.stats.Handling.rocketMultiplier(0, 2));
      assertEquals(0.55, net.tfminecraft.gunsandgadgets.guns.stats.Handling.rocketMultiplier(0, 22), 1e-9);
      assertEquals(1.0, net.tfminecraft.gunsandgadgets.guns.stats.Handling.rocketMultiplier(0, 60));
      var near = mock(LivingEntity.class);
      when(near.getLocation()).thenReturn(new Location(world, 0, 0, 0));
      when(near.getHealth()).thenReturn(100.0);
      when(player.getLocation()).thenReturn(new Location(world, 0, 0, 0));
      when(player.getHealth()).thenReturn(1000.0);
      when(world.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
          .thenReturn(List.of(near, player));
      // fired at the ground at one's feet: others take a tenth, the shooter all of it
      call(
          "explode",
          new Class<?>[] {Player.class, Location.class, double.class, double.class, int.class, double.class},
          player,
          new Location(world, 0, 0, 0),
          10.0,
          20,
          1,
          1.0);
      verify(near).damage(eq(2.0), any(org.bukkit.damage.DamageSource.class));
      verify(player).damage(eq(20.0), any(org.bukkit.damage.DamageSource.class));
      // a long shot hits in full, however fast the rocket flew
      call(
          "explode",
          new Class<?>[] {Player.class, Location.class, double.class, double.class, int.class, double.class},
          player,
          new Location(world, 0, 0, 0),
          10.0,
          20,
          3,
          50.0);
      verify(near).damage(eq(20.0), any(org.bukkit.damage.DamageSource.class));
      // a full distance inside the safe distance arms at once past it
      net.tfminecraft.gunsandgadgets.cache.Cache.rocketFullDistance = 2;
      assertEquals(1.0, net.tfminecraft.gunsandgadgets.guns.stats.Handling.rocketMultiplier(0, 3));
    } finally {
      net.tfminecraft.gunsandgadgets.cache.Cache.rocketSafeDistance = safe;
      net.tfminecraft.gunsandgadgets.cache.Cache.rocketMinMultiplier = min;
      net.tfminecraft.gunsandgadgets.cache.Cache.rocketFullDistance = full;
    }
  }

  @Test
  void rocketSelfDamageIsLinearAndIgnoresArmingTime() throws Exception {
    when(player.getLocation()).thenReturn(new Location(world, 0, 0, 4));
    when(world.getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble()))
        .thenReturn(List.of(player));
    for (int ticks : new int[] {0, 10, 30}) {
      call(
          "explode",
          new Class<?>[] {Player.class, Location.class, double.class, double.class, int.class, double.class},
          player,
          new Location(world, 0, 0, 0),
          10.0,
          20,
          ticks,
        0.0);
    }
    verify(player, times(3)).damage(eq(10.0), any(org.bukkit.damage.DamageSource.class));
    call(
        "explode",
        new Class<?>[] {Player.class, Location.class, double.class, double.class, int.class, double.class},
        player,
        new Location(world, 0, 0, 0),
        20.0,
        20,
        10,
        0.0);
    verify(player).damage(eq(20.0), any(org.bukkit.damage.DamageSource.class));
  }

  @Test
  void rocketFliesUntilFuseExpiresAndSchedulesExplosion() throws Exception {
    call(
        "startProjectileTask",
        new Class<?>[] {
          Player.class,
          Ammunition.class,
          Location.class,
          Vector.class,
          double.class,
          double.class,
          double.class,
          double.class,
          double.class,
          net.tfminecraft.vehicleframework.vehicles.ActiveVehicle.class,
          java.util.function.DoubleSupplier.class,
          Color.class
        },
        player,
        ammo("ROCKET"),
        new Location(world, 0, 0, 0),
        new Vector(0, 0, 1),
        0.0,
        100000.0,
        Cache.falloffStartDistance,
        10.0,
        20,
        null,
        (java.util.function.DoubleSupplier) () -> 0.5,
        (Color) null);
    server.getScheduler().performTicks(106);
    verify(world).playSound(any(Location.class), eq(Sound.ENTITY_GENERIC_EXPLODE), eq(8f), eq(1f));
    verify(world, atLeastOnce()).playSound(any(Location.class), eq("rocket"), eq(4f), eq(1.3f));
  }

  @Test
  void rocketUsesDefaultRangeAndBulletStopsOnImpact() {
    putInt("stat_value_speed", 1);
    ProjectileShooter.shootBullet(player, gun, ammo("ROCKET"));
    server.getScheduler().performTicks(2);
    server.getScheduler().cancelTasks(plugin);
    clearInvocations(world);
    terrain(
        block(Material.STONE, 0, 1, 1, false, List.of(new BoundingBox(-10, -10, -10, 10, 10, 10))));
    ProjectileShooter.shootBullet(player, gun, ammo());
    server.getScheduler().performTicks(2);
    verify(world).playSound(any(Location.class), eq(Sound.BLOCK_STONE_BREAK), eq(1f), eq(2f));
  }

  @Test
  void entityBeforeWallIsDamagedWithoutHittingFartherWall() throws Exception {
    var target = mock(LivingEntity.class);
    when(target.getHealth()).thenReturn(20.0);
    when(world.getBlockAt(anyInt(), anyInt(), anyInt()))
        .thenAnswer(
            i -> {
              int z = i.getArgument(2);
              return block(
                  z >= 1 ? Material.STONE : Material.AIR,
                  0,
                  0,
                  z,
                  z < 1,
                  List.of(new BoundingBox(0, 0, 0, 1, 1, 1)));
            });
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 0, .8), target));
    assertTrue(hits(ammo(), 1));
    verify(target).damage(eq(10.0), any(org.bukkit.damage.DamageSource.class));
    verify(world, never())
        .playSound(any(Location.class), eq(Sound.BLOCK_STONE_BREAK), anyFloat(), anyFloat());
  }

  @Test
  void rocketSpinRemainsFiniteAndExpiresWithDeterministicWobble() throws Exception {
    var count = new java.util.concurrent.atomic.AtomicInteger();
    java.util.function.DoubleSupplier random =
        () -> (count.getAndIncrement() / 3) % 2 == 0 ? Math.nextDown(1.0) : 0.0;
    call(
        "startProjectileTask",
        new Class<?>[] {
          Player.class,
          Ammunition.class,
          Location.class,
          Vector.class,
          double.class,
          double.class,
          double.class,
          double.class,
          double.class,
          net.tfminecraft.vehicleframework.vehicles.ActiveVehicle.class,
          java.util.function.DoubleSupplier.class,
          Color.class
        },
        player,
        ammo("ROCKET"),
        new Location(world, 0, 0, 0),
        new Vector(0, 0, 1),
        20.0,
        100000.0,
        Cache.falloffStartDistance,
        10.0,
        20,
        null,
        random,
        (Color) null);
    server.getScheduler().performTicks(106);
    var locations = ArgumentCaptor.forClass(Location.class);
    verify(world).playSound(locations.capture(), eq(Sound.ENTITY_GENERIC_EXPLODE), eq(8f), eq(1f));
    assertTrue(Double.isFinite(locations.getValue().getX()));
    assertTrue(Double.isFinite(locations.getValue().getY()));
    assertTrue(Double.isFinite(locations.getValue().getZ()));
    assertTrue(count.get() > 6);
  }

  @Test
  void registeredNonlivingVehicleReceivesRocketDamage() throws Exception {
    MockBukkit.createMockPlugin("VehicleFramework");
    var hitbox = mock(org.bukkit.entity.Interaction.class);
    var unrelated = mock(Entity.class);
    var vehicle = mock(net.tfminecraft.vehicleframework.vehicles.ActiveVehicle.class);
    var manager = mock(net.tfminecraft.vehicleframework.managers.VehicleManager.class);
    when(manager.get(hitbox)).thenReturn(vehicle);
    try (var framework = mockStatic(net.tfminecraft.vehicleframework.VehicleFramework.class)) {
      framework
          .when(net.tfminecraft.vehicleframework.VehicleFramework::getVehicleManager)
          .thenReturn(manager);
      when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
          .thenAnswer(
              i -> {
                Predicate<Entity> filter = i.getArgument(4);
                assertFalse(filter.test(unrelated));
                return filter.test(hitbox) ? new RayTraceResult(new Vector(0, 0, 1), hitbox) : null;
              });
      assertTrue(hits(ammo("ROCKET"), 1));
      verify(vehicle).damage("ROCKET", 10.0);
    }
  }

  @Test
  void stampedOrdinaryPartDoesNotSuppressMuzzle() {
    var part = mock(GunPart.class);
    PartLoader.get().put("ordinary", part);
    try {
      new GunCraftProvenance(List.of(new GGCraftPart("ordinary", 1)), 1).applyTo(gun);
      ProjectileShooter.shoot(player, gun, ammo());
      assertEquals(1, lights.constructed().size());
    } finally {
      PartLoader.get().remove("ordinary");
    }
  }

  @Test
  void forgedStatsScaleDamageAddPierceAndMoveFalloff() throws Exception {
    var target = mock(LivingEntity.class);
    when(target.getHealth()).thenReturn(100.0);
    when(world.rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any()))
        .thenReturn(new RayTraceResult(new Vector(0, 1.6, 1), target));
    // 10 damage at -50% is 5; 20 pierce from the parts makes all of it pierce armour.
    putInt("stat_value_damage_percent", -50);
    putInt("stat_value_pierce", 20);
    putInt("stat_value_falloff", 30);
    ProjectileShooter.shootBullet(player, gun, ammo());
    server.getScheduler().performTicks(1);
    verify(target).damage(eq(5.0), any(org.bukkit.damage.DamageSource.class));
    // A damage percent past -100 never heals.
    server.getScheduler().cancelTasks(plugin);
    clearInvocations(target);
    putInt("stat_value_damage_percent", -300);
    ProjectileShooter.shootBullet(player, gun, ammo());
    server.getScheduler().performTicks(1);
    verify(target, never()).damage(anyDouble(), any(org.bukkit.damage.DamageSource.class));
  }

  @Test
  void shotgunPelletsFanOutAroundTheAimByTheBarrelCone() {
    double oldTighten = Cache.coneTightenPerAccuracy;
    double oldMin = Cache.coneMinFactor;
    try {
      Cache.coneTightenPerAccuracy = 0.0;
      Cache.coneMinFactor = 0.4;
      var config = new YamlConfiguration();
      config.set("amount", 20);
      putInt("stat_value_range", 1);
      putInt("stat_value_spread", 10);
      var directions = ArgumentCaptor.forClass(Vector.class);
      ProjectileShooter.shootBullet(player, gun, new Ammunition("buckshot", config));
      server.getScheduler().performTicks(1);
      verify(world, times(20)).rayTraceEntities(any(), directions.capture(), anyDouble(), eq(.4), any());
      double widest = 0;
      for (Vector d : directions.getAllValues()) {
        double angle = d.angle(new Vector(0, 0, 1));
        widest = Math.max(widest, angle);
        assertTrue(angle <= Math.toRadians(10 * Math.sqrt(2) + 0.5));
      }
      // Accuracy 30 alone keeps pellets within 0.2 degrees; the 10 degree cone spreads them.
      assertTrue(widest > Math.toRadians(2));

      // Accuracy tightens the cone down to its floor (0.4 of 10 degrees).
      server.getScheduler().cancelTasks(plugin);
      clearInvocations(world);
      Cache.coneTightenPerAccuracy = 1.0;
      ProjectileShooter.shootBullet(player, gun, new Ammunition("buckshot", config));
      server.getScheduler().performTicks(1);
      directions = ArgumentCaptor.forClass(Vector.class);
      verify(world, times(20)).rayTraceEntities(any(), directions.capture(), anyDouble(), eq(.4), any());
      for (Vector d : directions.getAllValues()) {
        assertTrue(d.angle(new Vector(0, 0, 1)) <= Math.toRadians(4 * Math.sqrt(2) + 0.5));
      }

      // A single ball from a coned barrel flies on the gun's own spread.
      server.getScheduler().cancelTasks(plugin);
      clearInvocations(world);
      ProjectileShooter.shootBullet(player, gun, ammo());
      server.getScheduler().performTicks(1);
      directions = ArgumentCaptor.forClass(Vector.class);
      verify(world).rayTraceEntities(any(), directions.capture(), anyDouble(), eq(.4), any());
      assertTrue(directions.getValue().angle(new Vector(0, 0, 1)) < Math.toRadians(0.2));
    } finally {
      Cache.coneTightenPerAccuracy = oldTighten;
      Cache.coneMinFactor = oldMin;
    }
  }
}
