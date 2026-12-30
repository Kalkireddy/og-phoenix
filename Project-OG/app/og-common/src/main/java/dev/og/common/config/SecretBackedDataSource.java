package dev.og.common.config;

import dev.og.common.secrets.SecretProvider;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Unpooled connection source (wrapped by Hikari in the services, used bare by `migrate`) that asks the SecretProvider for credentials on every new
 * physical connection. Open connections survive a rotation; new ones use the new secret.
 * On an authentication failure the cache is dropped and the connection retried once.
 */
public class SecretBackedDataSource extends DriverManagerDataSource {

    private static final String INVALID_PASSWORD = "28P01";

    private final DbProperties db;
    private final SecretProvider secrets;

    public SecretBackedDataSource(DbProperties db, SecretProvider secrets) {
        super(db.url());
        this.db = db;
        this.secrets = secrets;
    }

    @Override
    public String getUsername() {
        return secrets.get(db.usernameSecret());
    }

    @Override
    public String getPassword() {
        return secrets.get(db.passwordSecret());
    }

    /** Hikari sets this from connection-timeout; pass it to the Postgres driver. */
    @Override
    public void setLoginTimeout(int seconds) {
        Properties props = new Properties();
        props.setProperty("loginTimeout", Integer.toString(seconds));
        setConnectionProperties(props);
    }

    @Override
    public Connection getConnection() throws SQLException {
        try {
            return super.getConnection();
        } catch (SQLException e) {
            if (!INVALID_PASSWORD.equals(e.getSQLState())) {
                throw e;
            }
            secrets.invalidate(db.usernameSecret());
            secrets.invalidate(db.passwordSecret());
            return super.getConnection();
        }
    }
}
