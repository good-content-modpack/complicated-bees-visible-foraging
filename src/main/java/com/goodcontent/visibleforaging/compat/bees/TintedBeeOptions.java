package com.goodcontent.visibleforaging.compat.bees;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.PrimitiveCodec;
import java.math.BigDecimal;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.FriendlyByteBuf;

/** NEW typed ID, never a changed payload on the legacy SimpleParticleType ID. */
public record TintedBeeOptions(int rgb) implements ParticleOptions {
    public static final int VERSION = 1, WIRE_BYTES = 4;
    private static final PrimitiveCodec<Number> RAW_NUMBER = new PrimitiveCodec<>() {
        @Override public <T> DataResult<Number> read(DynamicOps<T> ops, T input) { return ops.getNumberValue(input); }
        @Override public <T> T write(DynamicOps<T> ops, Number input) { return ops.createInt(input.intValue()); }
    };
    public static final Codec<TintedBeeOptions> CODEC = RAW_NUMBER.comapFlatMap(TintedBeeOptions::decodeRgb,
            TintedBeeOptions::rgb).fieldOf("rgb").codec();

    private static DataResult<TintedBeeOptions> decodeRgb(Number raw) {
        try {
            int rgb = new BigDecimal(raw.toString()).intValueExact();
            if (rgb >= 0 && rgb <= 0xffffff) return DataResult.success(new TintedBeeOptions(rgb));
        } catch (ArithmeticException | NumberFormatException ignored) {
            // Validate before narrowing, including fractional or nonfinite tags.
        }
        return DataResult.error(() -> "Not RGB24");
    }
    public static final Deserializer<TintedBeeOptions> DESERIALIZER = new Deserializer<>() {
        @Override public TintedBeeOptions fromCommand(ParticleType<TintedBeeOptions> type, StringReader reader) throws CommandSyntaxException {
            reader.expect(' ');
            int rgb = reader.readInt();
            if (rgb < 0 || rgb > 0xffffff) throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.readerInvalidInt().createWithContext(reader, rgb);
            return new TintedBeeOptions(rgb);
        }
        @Override public TintedBeeOptions fromNetwork(ParticleType<TintedBeeOptions> type, FriendlyByteBuf buffer) {
            // Particle options are an embedded value (e.g. in entity metadata), not a whole frame.
            if (buffer.readableBytes() < WIRE_BYTES) throw new IllegalArgumentException("Truncated bee v1 payload");
            if (buffer.readUnsignedByte() != VERSION) throw new IllegalArgumentException("Unsupported bee payload version");
            return new TintedBeeOptions(buffer.readUnsignedMedium());
        }
    };
    public TintedBeeOptions { if (rgb < 0 || rgb > 0xffffff) throw new IllegalArgumentException("Not RGB24"); }
    @Override public ParticleType<?> getType() { return SwarmParticles.TINTED_BEE.get(); }
    @Override public void writeToNetwork(FriendlyByteBuf buffer) { buffer.writeByte(VERSION); buffer.writeMedium(rgb); }
    @Override public String writeToString() { return "cross_mod_fixes:colony_bee_tinted_v1 " + rgb; }
}
