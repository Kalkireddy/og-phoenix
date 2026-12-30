package dev.og.common.secrets;

import org.springframework.core.env.Environment;

/** Reads secrets from environment variables (via Spring's Environment, so tests can set them). */
public class EnvSecretProvider implements SecretProvider {

    private final Environment env;

    public EnvSecretProvider(Environment env) {
        this.env = env;
    }

    @Override
    public String get(String name) {
        String value = env.getProperty(name);
        if (value == null) {
            throw new IllegalStateException("secret " + name + " is not set");
        }
        return value;
    }
}
