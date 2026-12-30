package com.neutralfighters;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.function.Function;

public class NeutralFighters implements ModInitializer {
    public static final String MOD_ID = "neutralfighters";

    public static EntityType<NeutralFighterEntity> NEUTRAL;
    public static EntityType<EliteFighterEntity> ELITE;

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    private static <T extends NeutralFighterEntity> EntityType<T> entity(String name, EntityType.EntityFactory<T> factory) {
        RegistryKey<EntityType<?>> key = RegistryKey.of(RegistryKeys.ENTITY_TYPE, id(name));
        return Registry.register(Registries.ENTITY_TYPE, key,
                EntityType.Builder.create(factory, SpawnGroup.CREATURE).dimensions(0.6f, 1.95f).build(key));
    }

    private static Item item(String name, Function<Item.Settings, Item> factory, Item.Settings settings) {
        RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, id(name));
        return Registry.register(Registries.ITEM, key, factory.apply(settings.registryKey(key)));
    }

    @Override
    public void onInitialize() {
        NEUTRAL = entity("neutral_fighter", NeutralFighterEntity::new);
        ELITE = entity("elite_fighter", EliteFighterEntity::new);
        FabricDefaultAttributeRegistry.register(NEUTRAL, NeutralFighterEntity.attributes(40));
        FabricDefaultAttributeRegistry.register(ELITE, NeutralFighterEntity.attributes(100));

        Item neutralEgg = item("neutral_fighter_spawn_egg", SpawnEggItem::new, new Item.Settings().spawnEgg(NEUTRAL));
        Item eliteEgg = item("elite_fighter_spawn_egg", SpawnEggItem::new, new Item.Settings().spawnEgg(ELITE));
        Item wand = item("command_wand", Item::new, new Item.Settings().maxCount(1));

        Registry.register(Registries.ITEM_GROUP, id("fighters"), FabricItemGroup.builder()
                .displayName(Text.translatable("itemGroup.neutralfighters.fighters"))
                .icon(() -> new ItemStack(wand))
                .entries((context, entries) -> {
                    entries.add(neutralEgg);
                    entries.add(eliteEgg);
                    entries.add(wand);
                })
                .build());

        CommandWand.register(wand);

        // Первая стадия элитного бойца не умирает, а переходит во вторую
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof EliteFighterEntity elite && elite.getStage() == 1
                    && !source.isOf(DamageTypes.GENERIC_KILL) && !source.isOf(DamageTypes.OUT_OF_WORLD)) {
                elite.startSecondStage();
                return false;
            }
            return true;
        });
    }
}
