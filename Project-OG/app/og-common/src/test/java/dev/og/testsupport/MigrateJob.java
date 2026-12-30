package dev.og.testsupport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * Runs {@code java -jar og-api-*.jar migrate} in a child process, configured only through
 * environment variables: the same artifact, entrypoint and config channel as the Helm
 * pre-upgrade Job. Every integration test gets its schema this way, so every test run
 * exercises the production migrate path.
 *
 * <p>The child's environment is scrubbed of the developer's app variables (see
 * {@link HermeticTestEnvironment}); only the OG_DB_* values passed here reach it.
 */
public final class MigrateJob {

    public record Result(int exitCode, String output) {
    }

    private static final long TIMEOUT_SECONDS = 120;
    private static final String PACKAGED_MIGRATIONS = "BOOT-INF/classes/db/migration/";

    private MigrateJob() {
    }

    /** Runs migrate and throws, with the job's output, unless it exits 0. */
    public static Result migrateOrFail(Path apiModuleDir, String jdbcUrl, String username, String password) {
        Result result = run(apiModuleDir, jdbcUrl, username, password);
        if (result.exitCode() != 0) {
            throw new IllegalStateException("migrate exited " + result.exitCode() + ":\n" + result.output());
        }
        return result;
    }

    /**
     * @param apiModuleDir the og-api module directory, relative to the running module
     *                     ({@code .} from og-api, {@code ../og-api} from og-worker)
     */
    public static Result run(Path apiModuleDir, String jdbcUrl, String username, String password) {
        Path jar = findJar(apiModuleDir);
        String java = ProcessHandle.current().info().command().orElse("java");
        try {
            Path log = Files.createTempFile("og-migrate-", ".log");
            ProcessBuilder pb = new ProcessBuilder(java, "-jar", jar.toString(), "migrate")
                    .redirectErrorStream(true)
                    .redirectOutput(log.toFile());
            Map<String, String> env = pb.environment();
            env.keySet().removeIf(HermeticTestEnvironment::configuresApp);
            env.put("OG_DB_URL", jdbcUrl);
            env.put("OG_DB_USERNAME", username);
            env.put("OG_DB_PASSWORD", password);
            Process process = pb.start();
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("migrate did not finish within " + TIMEOUT_SECONDS + "s:\n"
                        + Files.readString(log, StandardCharsets.UTF_8));
            }
            String output = Files.readString(log, StandardCharsets.UTF_8);
            Files.deleteIfExists(log);
            return new Result(process.exitValue(), output);
        } catch (IOException e) {
            throw new IllegalStateException("could not run " + jar, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted running " + jar, e);
        }
    }

    /**
     * The packaged og-api jar, refusing one whose migrations differ from the source tree.
     * Compares content, not file times: project.build.outputTimestamp gives every jar the same
     * fixed time, while a fresh checkout gives the sources the current time.
     */
    static Path findJar(Path apiModuleDir) {
        Path target = apiModuleDir.resolve("target");
        List<Path> jars;
        try (Stream<Path> files = Files.list(target)) {
            jars = files.filter(f -> f.getFileName().toString().matches("og-api-.*\\.jar")).toList();
        } catch (IOException e) {
            jars = List.of();
        }
        if (jars.size() != 1) {
            throw new IllegalStateException("expected exactly one og-api jar in " + target.toAbsolutePath()
                    + ", found " + jars + ". Integration tests run the packaged jar exactly as production"
                    + " does; build it first (`./mvnw verify` from app/ packages og-api before any IT runs).");
        }
        Path jar = jars.get(0);
        Path migrations = apiModuleDir.resolve("src/main/resources/db/migration");
        try {
            if (!packagedMigrations(jar).equals(sourceMigrations(migrations))) {
                throw new IllegalStateException(jar + " does not contain the same migrations as " + migrations
                        + "; it would apply stale migrations. Rebuild og-api.");
            }
        } catch (IOException e) {
            throw new IllegalStateException("cannot compare " + jar + " with " + migrations.toAbsolutePath(), e);
        }
        return jar;
    }

    private static Map<String, String> sourceMigrations(Path dir) throws IOException {
        Map<String, String> sql = new TreeMap<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path f : files.toList()) {
                sql.put(f.getFileName().toString(), Files.readString(f, StandardCharsets.UTF_8));
            }
        }
        return sql;
    }

    private static Map<String, String> packagedMigrations(Path jar) throws IOException {
        Map<String, String> sql = new TreeMap<>();
        try (JarFile file = new JarFile(jar.toFile())) {
            for (JarEntry entry : file.stream().toList()) {
                if (!entry.isDirectory() && entry.getName().startsWith(PACKAGED_MIGRATIONS)) {
                    sql.put(entry.getName().substring(PACKAGED_MIGRATIONS.length()),
                            new String(file.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8));
                }
            }
        }
        return sql;
    }
}
