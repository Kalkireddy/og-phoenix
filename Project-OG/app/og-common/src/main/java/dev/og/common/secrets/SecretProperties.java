package dev.og.common.secrets;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("og.secrets")
public record SecretProperties(Duration ttl) {
}
