package dev.og.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MigrateJobTest {

    @TempDir
    Path module;

    @Test
    void acceptsJarWithTheSameMigrationsEvenWhenItsFileTimeIsOlder() throws IOException {
        source("V1__init.sql", "create table orders ();");
        Path jar = jar("V1__init.sql", "create table orders ();");
        Files.setLastModifiedTime(jar, FileTime.from(Instant.parse("2000-01-01T00:00:00Z")));

        assertThat(MigrateJob.findJar(module)).isEqualTo(jar);
    }

    @Test
    void refusesJarWhoseMigrationWasEditedSince() throws IOException {
        source("V1__init.sql", "create table orders (id uuid);");
        jar("V1__init.sql", "create table orders ();");

        assertThatThrownBy(() -> MigrateJob.findJar(module)).hasMessageContaining("stale migrations");
    }

    @Test
    void refusesJarMissingANewMigration() throws IOException {
        source("V1__init.sql", "create table orders ();");
        source("V2__more.sql", "create table more ();");
        jar("V1__init.sql", "create table orders ();");

        assertThatThrownBy(() -> MigrateJob.findJar(module)).hasMessageContaining("stale migrations");
    }

    private void source(String name, String sql) throws IOException {
        Path dir = Files.createDirectories(module.resolve("src/main/resources/db/migration"));
        Files.writeString(dir.resolve(name), sql);
    }

    private Path jar(String name, String sql) throws IOException {
        Path jar = Files.createDirectories(module.resolve("target")).resolve("og-api-0.1.0-SNAPSHOT.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("BOOT-INF/classes/db/migration/" + name));
            out.write(sql.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        return jar;
    }
}
