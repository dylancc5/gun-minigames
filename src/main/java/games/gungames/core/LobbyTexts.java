package games.gungames.core;

import games.gungames.maps.LobbyMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The floating names in the lobby. They are never saved with the world, so each one is put back whenever it is missing. */
final class LobbyTexts {
    static final int EVERY = 5;
    private static final float NAME = 2, SMALL = 1.2f;

    private final ServerLevel level;
    private final List<Text> texts = new ArrayList<>();

    LobbyTexts(ServerLevel level, Supplier<Component> status, Supplier<Component> again) {
        this.level = level;
        LobbyMap.NAMES.forEach((at, name) -> texts.add(new Text(at, NAME, () -> Component.literal(name))));
        texts.add(new Text(LobbyMap.STATUS, NAME, status));
        texts.add(new Text(LobbyMap.AGAIN_TEXT, SMALL, again));
    }

    void tick() { texts.forEach(Text::update); }

    private static final class Floating extends TextDisplay {
        Floating(Level level) { super(EntityType.TEXT_DISPLAY, level); }
        @Override public boolean shouldBeSaved() { return false; }
    }

    private final class Text {
        private final Vec3 at;
        private final float scale;
        private final Supplier<Component> words;
        private Floating entity;
        private Component shown;

        Text(Vec3 at, float scale, Supplier<Component> words) {
            this.at = at;
            this.scale = scale;
            this.words = words;
        }

        void update() {
            if (!level.isPositionEntityTicking(BlockPos.containing(at))) return;
            Component now = words.get().copy().withStyle(ChatFormatting.BOLD);
            boolean missing = entity == null || entity.isRemoved();
            if (!missing && now.equals(shown)) return;
            if (missing) entity = new Floating(level);
            shown = now;
            entity.load(describe(entity.saveWithoutId(new CompoundTag()), now));
            entity.setPos(at);
            if (missing) level.addFreshEntity(entity);
        }

        private CompoundTag describe(CompoundTag tag, Component words) {
            tag.putString("text", Component.Serializer.toJson(words, level.registryAccess()));
            tag.putString("billboard", "center");
            tag.putString("alignment", "center");
            CompoundTag shape = new CompoundTag();
            shape.put("translation", floats(0, 0, 0));
            shape.put("scale", floats(scale, scale, scale));
            shape.put("left_rotation", floats(0, 0, 0, 1));
            shape.put("right_rotation", floats(0, 0, 0, 1));
            tag.put("transformation", shape);
            return tag;
        }
    }

    private static ListTag floats(float... values) {
        ListTag out = new ListTag();
        for (float v : values) out.add(FloatTag.valueOf(v));
        return out;
    }
}
