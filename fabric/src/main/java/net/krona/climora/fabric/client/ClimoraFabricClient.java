package net.krona.climora.fabric.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.krona.climora.client.LeafParticle;
import net.krona.climora.registry.ClimoraRegistries;

public final class ClimoraFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // Architectury 13's particle provider registry does nothing on 1.21.1: register with Fabric API.
        ParticleFactoryRegistry.getInstance().register(ClimoraRegistries.LEAF.get(), LeafParticle::provider);
    }
}
