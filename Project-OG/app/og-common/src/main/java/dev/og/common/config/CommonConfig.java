package dev.og.common.config;

import com.zaxxer.hikari.HikariDataSource;
import dev.og.common.secrets.CachingSecretProvider;
import dev.og.common.secrets.EnvSecretProvider;
import dev.og.common.secrets.SecretProperties;
import dev.og.common.secrets.SecretProvider;
import dev.og.common.stream.StreamProperties;
import java.time.Clock;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration
@EnableConfigurationProperties({DbProperties.class, SecretProperties.class, StreamProperties.class})
public class CommonConfig {

    /** Reads environment variables. In the cluster, External Secrets fills them from AWS Secrets Manager. */
    public static SecretProvider defaultSecretProvider(Environment env, SecretProperties props) {
        return new CachingSecretProvider(new EnvSecretProvider(env), props.ttl(), Clock.systemUTC());
    }

    @Bean
    SecretProvider secretProvider(Environment env, SecretProperties props) {
        return defaultSecretProvider(env, props);
    }

    /** Pool tuning still binds from spring.datasource.hikari.* (SPRING_DATASOURCE_HIKARI_*). */
    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource dataSource(DbProperties db, SecretProvider secrets) {
        HikariDataSource ds = new HikariDataSource();
        ds.setDataSource(new SecretBackedDataSource(db, secrets));
        return ds;
    }
}
