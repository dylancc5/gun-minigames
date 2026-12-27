package games.gungames.guns;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class GunNames {
    public static MutableComponent of(ResourceLocation id) {
        return TimelessAPI.getCommonGunIndex(id).map(g -> Component.translatable(g.getPojo().getName())).orElse(Component.literal(id.getPath()));
    }

    public static MutableComponent of(ItemStack weapon) {
        IGun api = IGun.getIGunOrNull(weapon);
        return api == null ? weapon.getHoverName().copy() : of(api.getGunId(weapon));
    }
}
