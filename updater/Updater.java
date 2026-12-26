import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Prism runs this before every launch. It updates the mods with packwiz; if that fails, the installed ones stay and the game starts with them. */
public final class Updater {
    private static final Path LIST = Path.of("packwiz.json"), MODS = Path.of("mods");
    private static final Pattern FILE = Pattern.compile("\"cachedLocation\":\"([^\"]+)\"");

    private final Path home, saved;

    private Updater(Path home) {
        this.home = home;
        saved = home.resolve("previous");
    }

    public static void main(String[] args) throws Exception {
        Path jar = Path.of(URI.create(Updater.class.getProtectionDomain().getCodeSource().getLocation().toString()));
        if (!new Updater(jar.getParent()).start(args[0])) {
            System.err.println("The mods couldn't be downloaded. Check your internet connection and press Play again.");
            System.exit(1);
        }
    }

    private boolean start(String url) throws IOException, InterruptedException {
        try {
            return run(url);
        } catch (IOException e) {
            System.err.println("The update stopped: " + e);
            return isComplete();
        }
    }

    private boolean run(String url) throws IOException, InterruptedException {
        if (!isComplete()) return packwiz(url, true) && isComplete();
        Set<Path> before = modFiles();
        save();
        if (packwiz(url, false) && isComplete()) return true;
        restore(before);
        System.out.println("No update this time. Starting with the installed version.");
        return true;
    }

    /** @param firstTime shows the progress window, with no time limit */
    private boolean packwiz(String url, boolean firstTime) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of(ProcessHandle.current().info().command().orElse("java"),
                "-jar", home.resolve("packwiz-installer-bootstrap.jar").toString(),
                "--bootstrap-no-update", "--bootstrap-main-jar", home.resolve("packwiz-installer.jar").toString()));
        if (!firstTime) command.add("-g");
        command.add(url);
        Process p = new ProcessBuilder(command).inheritIO().start();
        if (firstTime) return p.waitFor() == 0;
        if (p.waitFor(5, TimeUnit.MINUTES)) return p.exitValue() == 0;
        p.destroyForcibly().waitFor();
        return false;
    }

    private static List<Path> listed() throws IOException {
        if (!Files.exists(LIST)) return List.of();
        return FILE.matcher(Files.readString(LIST)).results().map(m -> Path.of(m.group(1))).toList();
    }

    private static boolean isComplete() throws IOException {
        List<Path> files = listed();
        return !files.isEmpty() && files.stream().allMatch(Files::exists);
    }

    private static Set<Path> modFiles() throws IOException {
        try (Stream<Path> files = Files.list(MODS)) { return files.collect(Collectors.toSet()); }
    }

    private void save() throws IOException {
        Files.createDirectories(saved);
        try (Stream<Path> old = Files.list(saved)) { for (Path p : old.toList()) Files.delete(p); }
        for (Path p : listed()) Files.copy(p, saved.resolve(p.getFileName()));
        Files.copy(LIST, saved.resolve(LIST));
    }

    private void restore(Set<Path> before) throws IOException {
        Files.copy(saved.resolve(LIST), LIST, StandardCopyOption.REPLACE_EXISTING);
        for (Path p : modFiles()) if (!before.contains(p)) Files.delete(p);
        for (Path p : listed()) Files.copy(saved.resolve(p.getFileName()), p, StandardCopyOption.REPLACE_EXISTING);
    }
}
