"""The mods in the pack, and the update list that friends' games read before every launch (packwiz format).
Run on its own, it downloads the mods and tools the build needs into libs/."""
import hashlib, pathlib, shutil, urllib.request, zipfile
ROOT = pathlib.Path(__file__).resolve().parent.parent
LIBS = ROOT / "libs"
OWNER, REPO = "dylancc5", "gun-minigames"
SITE = f"https://{OWNER}.github.io/{REPO}"
VERSIONS = {"minecraft": "1.21.1", "neoforge": "21.1.268"}
LWJGL = "3.3.3"
MODRINTH, PACKWIZ = "https://cdn.modrinth.com/data/", "https://github.com/packwiz/"
MODS = {
    "tacz": ("TaCZ", "tacz-neoforge-1.21.1-1.2.0-hotfix.jar", MODRINTH + "SzzJttH8/versions/tJiZL0He/",
             "cd14c1a2711164353c400e620459ca82f3f890e641789e79fa3710eea727973b36a09ec7330652fd52cf92664c7bd867e3df49fadb390da052df0c136b658349"),
    "battleroyale": ("Custom BattleRoyale", "battleroyale-0.5.7-neoforge-1.21.1.jar", MODRINTH + "5cs8CYZE/versions/hYYXtXio/",
                     "9096ffe751fc9e6a5f7f98f0a5d5a3ab315c0c28d3a62327ab00c727560f7f28f5546721a16cd7148f5012987856f25adde6c254df12f15e1df0f4b6a275acf4"),
    "e4mc": ("e4mc", "e4mc-neoforge-6.2.3.jar", MODRINTH + "qANg5Jrr/versions/HXD8kS5O/",
             "6d029c61c71503dbf03710a0a944b462fc0351a862db773d4ffe39ffe8d8a205d12a4f031361d82867d365a2335abbdc91859a2777108ca4c9c14fe243b92197"),
}
UPDATER = {
    "packwiz-installer-bootstrap.jar": (PACKWIZ + "packwiz-installer-bootstrap/releases/download/v0.0.3/",
                                        "2789f42ccc94806324b1de8159d47d1b59efe26b490cc315a8bb0609f37c9b1cd2642719845594f4664c5eb07cf0bc46aa3ab00b7cbc0baedb277d0937bae7f1"),
    "packwiz-installer.jar": (PACKWIZ + "packwiz-installer/releases/download/v0.5.14/",
                              "087cc113dece245b276d381be8da34a8ecf26e94ec7cb8b061a45a9f2b9d43e02308935d793efe3bcd71da8eeb1f5df57d860d6c9990f47eb5ee764f07435eaf"),
}
INSIDE_E4MC = "META-INF/jars/kaleido-config-0.3.3+1.3.2.jar"

def digest(data, kind="sha256"): return hashlib.new(kind, data).hexdigest()

def fetch():
    """Fills libs/ and refuses any file that isn't exactly the one we tested."""
    wanted = {f: (base, sha) for _, f, base, sha in MODS.values()} | UPDATER
    LIBS.mkdir(exist_ok=True)
    for name, (base, sha) in wanted.items():
        file = LIBS / name
        if file.exists() and digest(file.read_bytes(), "sha512") == sha: continue
        print("downloading", name, flush=True)
        data = urllib.request.urlopen(base + name, timeout=60).read()
        if digest(data, "sha512") != sha: raise SystemExit(f"{name} isn't the file we tested")
        file.write_bytes(data)
    nested = LIBS / "nested" / pathlib.Path(INSIDE_E4MC).name; nested.parent.mkdir(exist_ok=True)
    nested.write_bytes(zipfile.ZipFile(LIBS / MODS["e4mc"][1]).read(INSIDE_E4MC))

def write(site, version, jar, jar_url):
    """Adds this version's list to the site. Friends don't get it until `point`.
    Every file but pack.toml has a version in its name and never changes, so a stale page cache can't mix two versions."""
    (site / "mods").mkdir(parents=True, exist_ok=True)
    entries = [("Gun Minigames", jar.name, jar_url, digest(jar.read_bytes(), "sha512"))] + [(name, file, base + file, sha) for name, file, base, sha in MODS.values()]
    index = 'hash-format = "sha256"\n'
    for name, file, url, sha in entries:
        text = f'name = "{name}"\nfilename = "{file}"\nside = "both"\n\n[download]\nurl = "{url}"\nhash-format = "sha512"\nhash = "{sha}"\n'
        meta = f"mods/{file.removesuffix('.jar')}.pw.toml"
        (site / meta).write_text(text)
        index += f'\n[[files]]\nfile = "{meta}"\nhash = "{digest(text.encode())}"\nmetafile = true\n'
    (site / f"index-{version}.toml").write_text(index)
    versions = "".join(f'{k} = "{v}"\n' for k, v in VERSIONS.items())
    (site / f"pack-{version}.toml").write_text(f'name = "Gun Minigames"\nversion = "{version}"\npack-format = "packwiz:1.1.0"\n\n[index]\nfile = "index-{version}.toml"\n'
                                               f'hash-format = "sha256"\nhash = "{digest(index.encode())}"\n\n[versions]\n{versions}')

def point(site, version):
    """Sends everyone to this version on their next launch, newer or older."""
    shutil.copy(site / f"pack-{version}.toml", site / "pack.toml")

if __name__ == "__main__": fetch()
