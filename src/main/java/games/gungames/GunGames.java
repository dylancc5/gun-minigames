package games.gungames;

import com.mojang.logging.LogUtils;
import games.gungames.client.ClientEvents;
import games.gungames.core.Hub;
import games.gungames.core.Net;
import games.gungames.maps.Boundary;
import games.gungames.modes.Gadgets;
import games.gungames.modes.br.Guard;
import games.gungames.range.Target;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(GunGames.ID)
public final class GunGames {
    public static final String ID = "gungames";
    public static final Logger LOG = LogUtils.getLogger();

    public static String version() { return ModList.get().getModContainerById(ID).orElseThrow().getModInfo().getVersion().toString(); }

    public GunGames(IEventBus modBus, Dist dist) {
        modBus.addListener(Net::register);
        Boundary.register(modBus);
        Guard.register(modBus);
        Target.register(modBus);
        Hub.register(NeoForge.EVENT_BUS);
        Gadgets.register(NeoForge.EVENT_BUS);
        if (dist == Dist.CLIENT) ClientEvents.register(NeoForge.EVENT_BUS, modBus);
    }
}
