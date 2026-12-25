package aura.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Item 9 — backup & restore of the {@code data/} folder as a single zip.
 *
 * <p>Honesty rules enforced here and covered by tests:
 * <ul>
 *   <li>the backup contains only real files that exist right now (an empty
 *       data dir produces a valid empty zip, never a fabricated entry);</li>
 *   <li>restore refuses entries that would escape the data dir (absolute
 *       paths or {@code ..}) and refuses to run against a corrupt zip —
 *       the current data is never deleted first;</li>
 *   <li>each restored file is written to a temp file and moved into place,
 *       so an interrupted restore cannot half-write a JSON file.</li>
 * </ul>
 */
public final class DataBackup {

    private DataBackup() {}

    /** Zip every regular file under {@code dataDir} into {@code zipTarget}. */
    public static int export(Path dataDir, Path zipTarget) throws IOException {
        if (!Files.isDirectory(dataDir)) {
            throw new IOException("No data folder to back up yet: " + dataDir);
        }
        Path parent = zipTarget.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Path tmp = zipTarget.resolveSibling(zipTarget.getFileName() + ".tmp");
        int count = 0;
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(tmp))) {
            List<Path> files = listFiles(dataDir);
            for (Path file : files) {
                String entry = dataDir.relativize(file).toString().replace('\\', '/');
                zip.putNextEntry(new ZipEntry(entry));
                try (InputStream in = Files.newInputStream(file)) {
                    in.transferTo(zip);
                }
                zip.closeEntry();
                count++;
            }
        } catch (IOException e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
        Files.move(tmp, zipTarget, StandardCopyOption.REPLACE_EXISTING);
        return count;
    }

    /**
     * Extract {@code zipSource} into {@code dataDir}, replacing same-named
     * files. Returns the number of files written. Validates every entry
     * BEFORE writing anything, so a hostile/corrupt zip changes nothing.
     */
    public static int restore(Path zipSource, Path dataDir) throws IOException {
        // A non-zip file must be rejected loudly: ZipInputStream silently
        // reports "no entries" for random bytes, which would look like a
        // successful empty restore.
        byte[] head = new byte[2];
        try (java.io.InputStream in = Files.newInputStream(zipSource)) {
            if (in.read(head) != 2 || head[0] != 'P' || head[1] != 'K') {
                throw new IOException("That file is not an AURA backup zip — "
                        + "your current data was left untouched.");
            }
        }
        List<String> safe = new ArrayList<>();
        List<byte[]> payloads = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(zipSource))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String name = entry.getName().replace('\\', '/');
                if (name.startsWith("/") || name.contains("..") || name.contains(":")) {
                    throw new IOException("Refusing unsafe backup entry: " + entry.getName());
                }
                safe.add(name);
                payloads.add(zip.readAllBytes());
            }
        } catch (IOException e) {
            // Corrupt or hostile zip: nothing was written yet. A refusal above
            // already tells the truth — pass it through unchanged.
            if (e.getMessage() != null && e.getMessage().startsWith("Refusing")) throw e;
            throw new IOException("Backup could not be read — your current data was left untouched.", e);
        }
        Files.createDirectories(dataDir);
        int count = 0;
        for (int i = 0; i < safe.size(); i++) {
            Path target = dataDir.resolve(safe.get(i)).normalize();
            if (!target.startsWith(dataDir.normalize())) {
                throw new IOException("Refusing entry outside the data folder: " + safe.get(i));
            }
            Path tmp = target.resolveSibling(target.getFileName() + ".restore-tmp");
            Files.createDirectories(target.getParent());
            Files.write(tmp, payloads.get(i));
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            count++;
        }
        return count;
    }

    /** Every regular file under {@code root}, deterministic order. */
    static List<Path> listFiles(Path root) throws IOException {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isRegularFile).sorted().forEach(out::add);
        }
        return out;
    }
}
