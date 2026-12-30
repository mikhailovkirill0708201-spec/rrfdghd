package com.neutralfighters;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

public class NeutralFighterEntity extends PathAwareEntity {
    protected ItemStack food = ItemStack.EMPTY;
    private int eatCooldown;
    private LivingEntity commanded;

    public NeutralFighterEntity(EntityType<? extends NeutralFighterEntity> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder attributes(double health) {
        return PathAwareEntity.createMobAttributes()
                .add(EntityAttributes.MAX_HEALTH, health)
                .add(EntityAttributes.MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.ATTACK_DAMAGE, 3.0)
                .add(EntityAttributes.FOLLOW_RANGE, 40.0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.add(5, new WanderAroundFarGoal(this, 0.8));
        goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
        goalSelector.add(7, new LookAroundGoal(this));
        // Только ответная агрессия: сам боец никого не ищет
        targetSelector.add(1, new RevengeGoal(this));
    }

    public void command(LivingEntity target) {
        commanded = target;
        setTarget(target);
    }

    @Override
    public void tickMovement() {
        tickHandSwing();
        super.tickMovement();
    }

    @Override
    protected void mobTick(ServerWorld world) {
        super.mobTick(world);
        if (commanded != null) {
            if (commanded.isAlive() && !commanded.isRemoved() && commanded.getEntityWorld() == world) {
                setTarget(commanded);
            } else {
                commanded = null;
                setTarget(null);
            }
        }
        if (eatCooldown > 0) eatCooldown--;
        if (eatCooldown == 0 && !food.isEmpty() && getHealth() < getMaxHealth() * 0.5f) eat();
        if (age % 10 == 0) pickUpItems(world);
    }

    private void eat() {
        if (food.isOf(Items.ENCHANTED_GOLDEN_APPLE)) {
            heal(20);
            addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 400, 1));
            addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 2400, 3));
            addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 6000, 0));
        } else if (food.isOf(Items.GOLDEN_APPLE)) {
            heal(10);
            addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 1));
            addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 2400, 0));
        } else {
            FoodComponent component = food.get(DataComponentTypes.FOOD);
            if (component != null) heal(component.nutrition());
        }
        food.decrement(1);
        eatCooldown = 100;
        swingHand(Hand.OFF_HAND);
        playSound(SoundEvents.ENTITY_PLAYER_BURP, 1.0f, 1.0f);
    }

    private void pickUpItems(ServerWorld world) {
        for (ItemEntity drop : world.getEntitiesByClass(ItemEntity.class, getBoundingBox().expand(8, 3, 8),
                e -> e.isAlive() && !e.cannotPickup() && wants(e.getStack()))) {
            if (squaredDistanceTo(drop) > 4) {
                if (getTarget() == null) getNavigation().startMovingTo(drop, 1.0);
                return;
            }
            take(world, drop);
            return;
        }
    }

    private static boolean isFood(ItemStack stack) {
        return stack.contains(DataComponentTypes.FOOD) && !stack.isOf(Items.ROTTEN_FLESH)
                && !stack.isOf(Items.SPIDER_EYE) && !stack.isOf(Items.PUFFERFISH)
                && !stack.isOf(Items.POISONOUS_POTATO) && !stack.isOf(Items.CHORUS_FRUIT);
    }

    private static boolean isWeapon(ItemStack stack) {
        return stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES)
                || stack.isOf(Items.TRIDENT) || stack.isOf(Items.MACE);
    }

    /** Слот, в который стоит надеть предмет, или null, если он не лучше текущего. */
    private EquipmentSlot betterSlot(ItemStack stack) {
        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        EquipmentSlot slot = null;
        if (isWeapon(stack)) slot = EquipmentSlot.MAINHAND;
        else if (equippable != null && equippable.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR) slot = equippable.slot();
        if (slot == null) return null;
        ItemStack current = getEquippedStack(slot);
        return current.isEmpty() || score(stack, slot) > score(current, slot) ? slot : null;
    }

    private static double score(ItemStack stack, EquipmentSlot slot) {
        RegistryEntry<EntityAttribute> wanted = slot == EquipmentSlot.MAINHAND
                ? EntityAttributes.ATTACK_DAMAGE : EntityAttributes.ARMOR;
        double score = stack.getEnchantments().getEnchantments().size() * 0.5;
        AttributeModifiersComponent modifiers = stack.getOrDefault(
                DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT);
        for (AttributeModifiersComponent.Entry entry : modifiers.modifiers()) {
            if (entry.attribute().equals(wanted) || entry.attribute().equals(EntityAttributes.ARMOR_TOUGHNESS)) {
                score += entry.modifier().value();
            }
        }
        return score;
    }

    private boolean wants(ItemStack stack) {
        if (betterSlot(stack) != null) return true;
        return isFood(stack) && (food.isEmpty()
                || ItemStack.areItemsAndComponentsEqual(food, stack) && food.getCount() < food.getMaxCount());
    }

    private void take(ServerWorld world, ItemEntity drop) {
        ItemStack stack = drop.getStack();
        EquipmentSlot slot = betterSlot(stack);
        int amount = 1;
        if (slot != null) {
            ItemStack old = getEquippedStack(slot);
            if (!old.isEmpty()) dropStack(world, old.copy());
            equipStack(slot, stack.copyWithCount(1));
        } else if (food.isEmpty()) {
            amount = stack.getCount();
            food = stack.copy();
        } else {
            amount = Math.min(stack.getCount(), food.getMaxCount() - food.getCount());
            food.increment(amount);
        }
        sendPickup(drop, amount);
        stack.decrement(amount);
        if (stack.isEmpty()) drop.discard();
        playSound(SoundEvents.ENTITY_ITEM_PICKUP, 0.6f, 1.0f);
    }

    /** 100% выпадение всей экипировки и запасов еды. */
    @Override
    protected void dropEquipment(ServerWorld world, DamageSource source, boolean causedByPlayer) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = getEquippedStack(slot);
            if (!stack.isEmpty()) {
                dropStack(world, stack.copy());
                equipStack(slot, ItemStack.EMPTY);
            }
        }
        if (!food.isEmpty()) dropStack(world, food.copy());
        food = ItemStack.EMPTY;
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    protected void writeCustomData(WriteView view) {
        super.writeCustomData(view);
        if (!food.isEmpty()) view.put("Food", ItemStack.CODEC, food);
    }

    @Override
    protected void readCustomData(ReadView view) {
        super.readCustomData(view);
        food = view.read("Food", ItemStack.CODEC).orElse(ItemStack.EMPTY);
    }
}
