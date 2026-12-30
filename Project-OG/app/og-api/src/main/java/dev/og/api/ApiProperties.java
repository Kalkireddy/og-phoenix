package dev.og.api;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties("og.api")
public record ApiProperties(List<String> corsAllowedOrigins, boolean chaosEnabled, DataSize leakChunk, int floodMax) {
}
