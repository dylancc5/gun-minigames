package games.gungames.guns;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.resource.index.CommonGunIndex;
import com.tacz.guns.resource.pojo.data.gun.Bolt;
import com.tacz.guns.resource.pojo.data.gun.BulletData;
import com.tacz.guns.resource.pojo.data.gun.ExtraDamage;
import com.tacz.guns.resource.pojo.data.gun.GunData;
import games.gungames.core.Tuning;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** TaCZ lists shotgun damage per shell, split across pellets. Every gun TaCZ has loaded, ranked into tiers by estimated seconds to kill an iron-armored player, as the harmonic mean of close and medium range with half the shots missing. */
public final class GunCatalog {
    private static final double CLOSE = 8, MEDIUM = 30, IRON_REDUCTION = 0.45, HIT_RATE = 0.5, RELOAD_SECONDS = 2.5;

    public final List<Gun> guns;

    public GunCatalog(Tuning tuning) {
        List<Gun> normal = new ArrayList<>(), special = new ArrayList<>();
        for (var e : TimelessAPI.getAllCommonGunIndex()) {
            ResourceLocation id = e.getKey();
            if (tuning.bannedGuns.contains(id.toString())) continue;
            CommonGunIndex index = e.getValue();
            double close = secondsToKill(index.getGunData(), CLOSE, 0.9, 20 * tuning.toughness), medium = secondsToKill(index.getGunData(), MEDIUM, 0.2, 20 * tuning.toughness);
            double ttk = 2 / (1 / close + 1 / medium);
            boolean isSpecial = index.getType().equals("rpg") || id.getPath().equals("minigun");
            (isSpecial ? special : normal).add(new Gun(id, index.getType(), Gun.SPECIAL, ttk));
        }
        normal.sort(Comparator.comparingDouble(Gun::secondsToKill).reversed().thenComparing(g -> g.id().toString()));
        List<Gun> all = new ArrayList<>(special);
        for (int i = 0; i < normal.size(); i++) {
            Gun g = normal.get(i);
            int tier = tuning.tierOverrides.getOrDefault(g.id().toString(), 1 + i * 5 / normal.size());
            all.add(new Gun(g.id(), g.type(), tier, g.secondsToKill()));
        }
        guns = List.copyOf(all);
    }

    public Optional<Gun> find(String id) {
        return guns.stream().filter(g -> g.id().toString().equals(id)).findFirst();
    }

    private static double secondsToKill(GunData d, double range, double pelletsLanding, double health) {
        BulletData b = d.getBulletData();
        ExtraDamage extra = b.getExtraDamage();
        double damage = b.getDamageAmount();
        double pierce = 0;
        if (extra != null) {
            pierce = Math.min(1, extra.getArmorIgnore());
            if (extra.getDamageAdjust() != null) {
                for (var step : extra.getDamageAdjust()) {
                    if (step.getDistance() >= range) {
                        damage = step.getDamage();
                        break;
                    }
                }
            }
        }
        double landing = b.getBulletAmount() > 1 ? pelletsLanding : 1;
        double perShot = damage * landing * (1 - IRON_REDUCTION * (1 - pierce));
        int shots = Math.max(1, (int) Math.ceil(health / Math.max(0.1, perShot) / HIT_RATE));
        double interval = 60.0 / Math.max(1, d.getRoundsPerMinute());
        if (d.getBolt() == Bolt.MANUAL_ACTION) interval = Math.max(interval, d.getBoltActionTime());
        int reloads = (shots - 1) / Math.max(1, d.getAmmoAmount());
        return (shots - 1) * interval + reloads * RELOAD_SECONDS + d.getAimTime();
    }
}
