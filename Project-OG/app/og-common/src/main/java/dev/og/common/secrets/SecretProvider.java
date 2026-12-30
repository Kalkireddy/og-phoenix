package dev.og.common.secrets;

/**
 * Source of credentials. The env-var implementation is the default. Another source, such as
 * a direct call to AWS Secrets Manager, can replace it by declaring its own {@code SecretProvider} bean.
 */
public interface SecretProvider {

    /** Returns the secret value, or throws {@link IllegalStateException} if it does not exist. */
    String get(String name);

    /** Drops any cached value so the next {@link #get} reads the backend. Called on auth failure. */
    default void invalidate(String name) {
    }
}
