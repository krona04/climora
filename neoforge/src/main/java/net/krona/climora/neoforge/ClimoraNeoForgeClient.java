package net.krona.climora.neoforge;

import net.krona.climora.client.LeafParticle;
import net.krona.climora.registry.ClimoraRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** Client-only registrations on NeoForge. Only loaded on the client. */
final class ClimoraNeoForgeClient {
    private ClimoraNeoForgeClient() {
    }

    static void init(IEventBus modBus) {
        // Architectury 13's particle provider registry does nothing on 1.21.1: register with NeoForge's event.
        modBus.addListener((RegisterParticleProvidersEvent event) ->
                event.registerSpriteSet(ClimoraRegistries.LEAF.get(), LeafParticle::provider));
    }
}
