#!/usr/bin/env python3
"""Build dist/Gun-Minigames.zip, the Prism instance friends import once. It holds no mods, only the updater that fetches them.
--install switches the host's own instance to the same updates and keeps its world, settings and logs."""
import argparse, json, os, pathlib, shutil, subprocess, sys, tempfile, time, zipfile
import pack
ROOT = pack.ROOT
PRISM = pathlib.Path.home() / "Library/Application Support/PrismLauncher/instances"
INSTANCE = PRISM / "Gun Minigames"
FOLDER, COMMAND = "updater", '"$INST_JAVA" -jar updater/updater.jar {}/pack.toml'
JAVA = pathlib.Path(os.environ.get("JAVA_HOME", pathlib.Path.home() / "Library/Java/JavaVirtualMachines/ms-21.0.8/Contents/Home")) / "bin"

def build_updater(into):
    """The launcher and the packwiz files it runs."""
    pack.fetch(); into.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as t:
        subprocess.run([JAVA / "javac", "--release", "21", "-d", t, ROOT / "updater/Updater.java"], check=True)
        subprocess.run([JAVA / "jar", "cfe", into / "updater.jar", "Updater", "-C", t, "."], check=True)
    for name in pack.UPDATER: shutil.copy(pack.LIBS / name, into)

def command(site):
    """The launch command as Prism stores it: a quoted value with its quotes escaped."""
    return 'PreLaunchCommand="' + COMMAND.format(site).replace('"', '\\"') + '"'

def build_zip(out, site=pack.SITE):
    component = lambda uid, version, **more: {"uid": uid, "version": version, "cachedVersion": version, **more}
    components = [
        component("org.lwjgl3", pack.LWJGL, cachedName="LWJGL 3", dependencyOnly=True),
        component("net.minecraft", pack.VERSIONS["minecraft"], cachedName="Minecraft", important=True, cachedRequires=[{"uid": "org.lwjgl3", "suggests": pack.LWJGL}]),
        component("net.neoforged", pack.VERSIONS["neoforge"], cachedName="NeoForge", cachedRequires=[{"uid": "net.minecraft", "equals": pack.VERSIONS["minecraft"]}])]
    config = ["[General]", "ConfigVersion=1.3", "InstanceType=OneSix", "name=Gun Minigames", "OverrideMemory=true", "MinMemAlloc=1024", "MaxMemAlloc=4096", "OverrideCommands=true", command(site), "WrapperCommand=", "PostExitCommand="]
    out.parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory() as t, zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("instance.cfg", "\n".join(config) + "\n")
        z.writestr("mmc-pack.json", json.dumps({"components": components, "formatVersion": 1}, indent=4))
        build_updater(pathlib.Path(t))
        for f in sorted(pathlib.Path(t).iterdir()): z.write(f, f"minecraft/{FOLDER}/{f.name}")
    print("pack", out, out.stat().st_size // 1024, "KB")

def install(instance, site=pack.SITE):
    """Prism keeps instance.cfg in memory and writes it back, so it has to be closed."""
    if subprocess.run(["pgrep", "-if", "PrismLauncher"], stdout=subprocess.DEVNULL).returncode == 0: sys.exit("not installed: quit Prism and Minecraft first")
    backup = ROOT / "dist" / time.strftime("before-update-%Y%m%d-%H%M%S")
    shutil.copytree(instance, backup); print("backup", backup)
    build_updater(instance / "minecraft" / FOLDER)
    cfg = instance / "instance.cfg"
    lines = ["OverrideCommands=true" if l.startswith("OverrideCommands=") else command(site) if l.startswith("PreLaunchCommand=") else l for l in cfg.read_text().splitlines()]
    for wanted in ("OverrideCommands=true", command(site)):
        if wanted not in lines: lines.insert(lines.index("[General]") + 1, wanted)
    cfg.write_text("\n".join(lines) + "\n")
    names = [file for _, file, _, _ in pack.MODS.values()]
    for f in (instance / "minecraft/mods").glob("*.jar"):
        if f.name in names or f.name.startswith("gungames-"): f.unlink()
    print("updates by itself from now on:", instance)

if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__); ap.add_argument("--install", action="store_true"); a = ap.parse_args()
    build_zip(ROOT / "dist/Gun-Minigames.zip")
    if a.install: install(INSTANCE)
