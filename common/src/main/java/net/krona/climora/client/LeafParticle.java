package net.krona.climora.client;

import net.krona.climora.weather.Wind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A leaf torn off a tree by the wind ({@link WindLeaves}). The air carries it: it tends towards the wind's
 * velocity where it is, flutters and spins as it goes, and sinks slowly. Tinted with the colour of the leaves
 * it came from.
 */
public final class LeafParticle extends TextureSheetParticle {
    /** Share of the difference to the wind's velocity a leaf makes up per tick: leaves are light. */
    private static final float CARRY = 0.12F;
    private static final float SINK_SPEED = 0.05F;

    @Nullable
    private static SpriteSet sprites;
    private static int alive;

    private final float flutterPhase;
    private final float spin;

    private LeafParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, int color) {
        super(level, x, y, z, xd, yd, zd);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.gravity = 0.0F;
        this.friction = 1.0F;
        this.hasPhysics = true;
        this.quadSize = 0.06F + random.nextFloat() * 0.04F;
        this.lifetime = 100 + random.nextInt(100);
        this.flutterPhase = random.nextFloat() * Mth.TWO_PI;
        this.spin = (random.nextFloat() - 0.5F) * 0.4F;
        this.roll = random.nextFloat() * Mth.TWO_PI;
        this.oRoll = roll;
        setColor((color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F);
        if (sprites != null) {
            pickSprite(sprites);
        }
        alive++;
    }

    /** Spawns a leaf, unless the sprites are not loaded yet. */
    static void spawn(ClientLevel level, double x, double y, double z, Vec3 velocity, int color) {
        if (sprites != null) {
            Minecraft.getInstance().particleEngine.add(
                    new LeafParticle(level, x, y, z, velocity.x, velocity.y, velocity.z, color));
        }
    }

    static boolean hasSprites() {
        return sprites != null;
    }

    /** Leaves in the air right now, so the spawner can keep their number in bounds. */
    public static int alive() {
        return alive;
    }

    @Override
    public void tick() {
        super.tick();
        if (removed) {
            return;
        }
        oRoll = roll;
        if (onGround) {
            // Lying on the ground: still, and gone soon.
            xd *= 0.5;
            zd *= 0.5;
            age = Math.max(age, lifetime - 20);
            return;
        }
        Vec3 wind = Wind.at(level, x, y, z).scale(Wind.BLOCKS_PER_TICK_PER_MPS);
        float flutter = Mth.sin(age * 0.35F + flutterPhase);
        xd += (wind.x - xd) * CARRY;
        zd += (wind.z - zd) * CARRY;
        yd += (-SINK_SPEED + 0.03F * flutter - yd) * 0.2F;
        roll += spin * (1.0F + Math.abs(flutter));
        if (age > lifetime - 20) {
            alpha = (lifetime - age) / 20.0F;
        }
    }

    @Override
    public void remove() {
        if (!removed) {
            alive--;
        }
        super.remove();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    /**
     * Registered for {@code climora:leaf} by each loader's own API (Architectury 13's particle registry does
     * nothing on 1.21.1). Only keeps the sprites: the leaves are spawned with their colour.
     */
    public static ParticleProvider<SimpleParticleType> provider(SpriteSet spriteSet) {
        sprites = spriteSet;
        return (type, level, x, y, z, xd, yd, zd) -> new LeafParticle(level, x, y, z, xd, yd, zd, 0x48B518);
    }
}
