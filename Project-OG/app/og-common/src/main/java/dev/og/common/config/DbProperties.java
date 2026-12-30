package dev.og.common.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * OG_DB_URL, plus the <em>names</em> of the secrets holding the credentials. Both username and
 * password go through the SecretProvider so alternating-users rotation works too.
 */
@Validated
@ConfigurationProperties("og.db")
public record DbProperties(
        // An unset OG_DB_URL binds as the literal "${OG_DB_URL}"; fail on that, not at first connect.
        @Pattern(regexp = "jdbc:.+", message = "must be a JDBC URL; is OG_DB_URL set?") String url,
        @NotBlank String usernameSecret,
        @NotBlank String passwordSecret) {
}
