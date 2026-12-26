package games.gungames.client;

import link.e4mc.Config;

/** Whether e4mc gives the world a public address. Off again every time the game starts. */
final class PublicAddress {
    static boolean isOn() { return Config.INSTANCE.hostEnabled.value(); }
    static void set(boolean on) { Config.INSTANCE.hostEnabled.setOverride(on); }
}
