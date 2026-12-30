package com.neutralfighters;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CommandWand {
    private static final Map<UUID, UUID> SELECTED = new HashMap<>();

    public static void register(Item wand) {
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (hand != Hand.MAIN_HAND || player.isSpectator() || !player.getStackInHand(hand).isOf(wand)) {
                return ActionResult.PASS;
            }
            // SUCCESS отменяет обычный урон жезлом; на клиенте пакет всё равно уходит на сервер
            if (!(world instanceof ServerWorld serverWorld)) return ActionResult.SUCCESS;
            if (!(target instanceof LivingEntity living)) return ActionResult.SUCCESS;

            UUID selectedId = SELECTED.get(player.getUuid());
            Entity selected = selectedId == null ? null : serverWorld.getEntity(selectedId);

            if (selected instanceof NeutralFighterEntity fighter && fighter.isAlive() && fighter != living) {
                fighter.command(living);
                SELECTED.remove(player.getUuid());
                player.sendMessage(Text.literal("§cЦель назначена!"), false);
                serverWorld.spawnParticles(ParticleTypes.ANGRY_VILLAGER,
                        living.getX(), living.getY() + living.getHeight(), living.getZ(), 8, 0.3, 0.2, 0.3, 0);
            } else if (living instanceof NeutralFighterEntity fighter) {
                SELECTED.put(player.getUuid(), fighter.getUuid());
                player.sendMessage(Text.literal("§aБоец выбран!"), false);
                serverWorld.spawnParticles(ParticleTypes.HAPPY_VILLAGER,
                        fighter.getX(), fighter.getY() + 1.2, fighter.getZ(), 20, 0.4, 0.8, 0.4, 0);
            } else {
                player.sendMessage(Text.literal("§7Сначала ударьте бойца жезлом"), false);
            }
            return ActionResult.SUCCESS;
        });
    }
}
