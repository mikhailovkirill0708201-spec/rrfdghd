package com.neutralfighters.client;

import com.neutralfighters.NeutralFighters;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.render.entity.EntityRendererFactories;

public class NeutralFightersClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererFactories.register(NeutralFighters.NEUTRAL, ctx -> new FighterRenderer<>(ctx, "neutral_fighter"));
        EntityRendererFactories.register(NeutralFighters.ELITE, ctx -> new FighterRenderer<>(ctx, "elite_fighter"));
    }
}
