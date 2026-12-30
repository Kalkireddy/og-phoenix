package dev.og.common.stream;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Bound from OG_STREAM_KEY / OG_STREAM_GROUP. */
@Validated
@ConfigurationProperties("og.stream")
public record StreamProperties(@NotBlank String key, @NotBlank String group) {
}
