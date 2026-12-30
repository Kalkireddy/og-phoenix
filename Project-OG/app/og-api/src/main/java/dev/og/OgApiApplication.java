package dev.og;

import dev.og.api.migrate.MigrateCommand;
import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class OgApiApplication {

    /**
     * {@code java -jar og-api.jar} serves traffic. {@code java -jar og-api.jar migrate} applies
     * Flyway migrations and exits; see {@link MigrateCommand}.
     */
    public static void main(String[] args) {
        if (args.length > 0 && "migrate".equals(args[0])) {
            System.exit(MigrateCommand.run(Arrays.copyOfRange(args, 1, args.length)));
        }
        SpringApplication.run(OgApiApplication.class, args);
    }
}
