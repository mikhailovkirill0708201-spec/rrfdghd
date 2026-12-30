package com.neutralfighters;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.*;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class EliteFighterEntity extends NeutralFighterEntity {
    private int stage = 1;
    private int abilityCooldown = 100;

    public EliteFighterEntity(EntityType<? extends EliteFighterEntity> type, World world) {
        super(type, world);
    }

    public int getStage() {
        return stage;
    }

    @Override
    public @Nullable EntityData initialize(ServerWorldAccess world, LocalDifficulty difficulty,
                                           SpawnReason reason, @Nullable EntityData data) {
        EntityData result = super.initialize(world, difficulty, reason, data);
        equipStack(EquipmentSlot.HEAD, gear(Items.DIAMOND_HELMET, Items.NETHERITE_HELMET));
        equipStack(EquipmentSlot.CHEST, gear(Items.DIAMOND_CHESTPLATE, Items.NETHERITE_CHESTPLATE));
        equipStack(EquipmentSlot.LEGS, gear(Items.DIAMOND_LEGGINGS, Items.NETHERITE_LEGGINGS));
        equipStack(EquipmentSlot.FEET, gear(Items.DIAMOND_BOOTS, Items.NETHERITE_BOOTS));
        ItemStack sword = gear(Items.DIAMOND_SWORD, Items.NETHERITE_SWORD);
        enchant(world, sword, Enchantments.SHARPNESS, 2 + random.nextInt(2));
        enchant(world, sword, Enchantments.UNBREAKING, 2);
        equipStack(EquipmentSlot.MAINHAND, sword);
        food = new ItemStack(Items.GOLDEN_APPLE, 6);
        return result;
    }

    private ItemStack gear(Item diamond, Item netherite) {
        return new ItemStack(random.nextBoolean() ? diamond : netherite);
    }

    private static void enchant(ServerWorldAccess world, ItemStack stack, RegistryKey<Enchantment> key, int level) {
        RegistryEntry<Enchantment> entry = world.getRegistryManager()
                .getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(key);
        stack.addEnchantment(entry, level);
    }

    public void startSecondStage() {
        stage = 2;
        EntityAttributeInstance maxHealth = getAttributeInstance(EntityAttributes.MAX_HEALTH);
        if (maxHealth != null) maxHealth.setBaseValue(160);
        setHealth(160);
        clearStatusEffects();
        setFireTicks(0);
        timeUntilRegen = 40;
        abilityCooldown = 100;
        food = new ItemStack(Items.GOLDEN_APPLE, 6);
        setCustomName(Text.literal("§cЭлитный боец [2 Стадия]"));
        setCustomNameVisible(true);

        if (getEntityWorld() instanceof ServerWorld world) {
            LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.TRIGGERED);
            if (bolt != null) {
                bolt.refreshPositionAndAngles(getX(), getY(), getZ(), 0, 0);
                bolt.setCosmetic(true);
                world.spawnEntity(bolt);
            }
            world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 1, getZ(), 80, 0.6, 1.0, 0.6, 0.1);
            world.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 40, 0.5, 0.8, 0.5, 0.05);
            playSound(SoundEvents.ENTITY_WITHER_SPAWN, 0.7f, 1.3f);
        }
    }

    @Override
    protected void mobTick(ServerWorld world) {
        super.mobTick(world);
        if (stage != 2) return;
        if (abilityCooldown > 0) {
            abilityCooldown--;
            return;
        }
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive() || squaredDistanceTo(target) > 256 || !canSee(target)) return;
        if (target instanceof PlayerEntity player && (player.isCreative() || player.isSpectator())) return;

        Vec3d offset = new Vec3d(target.getX() - getX(), 0, target.getZ() - getZ()).normalize().multiply(1.2);
        world.spawnParticles(ParticleTypes.PORTAL, target.getX(), target.getY() + 1, target.getZ(), 40, 0.3, 0.6, 0.3, 0.2);
        target.requestTeleport(getX() + offset.x, getY(), getZ() + offset.z);
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 3));
        swingHand(Hand.MAIN_HAND);
        target.damage(world, getDamageSources().mobAttack(this), 16.0f);
        world.spawnParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 1, target.getZ(), 1, 0, 0, 0, 0);
        playSound(SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.5f, 0.6f);
        abilityCooldown = 100;
    }

    @Override
    protected void writeCustomData(WriteView view) {
        super.writeCustomData(view);
        view.putInt("Stage", stage);
    }

    @Override
    protected void readCustomData(ReadView view) {
        super.readCustomData(view);
        stage = view.getInt("Stage", 1);
    }
}
