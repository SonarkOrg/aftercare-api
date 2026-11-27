package com.aftercare.aftercareapi.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.function.Supplier;

/**
 * In dev, qa, staging and prod the API must not connect as a superuser or as the owner of the schema
 * (PRIV-A-52): migrations run as FLYWAY_USER, the runtime role only has DML. Does nothing in local and test.
 * Messages never contain a value.
 */
@Component
public class DatabaseRoleGuard implements InitializingBean {

    private final Environment env;
    private final Supplier<DbRoleInspector> inspectorFactory;

    @org.springframework.beans.factory.annotation.Autowired
    public DatabaseRoleGuard(Environment env, DataSource dataSource) {
        this(env, () -> new JdbcDbRoleInspector(dataSource));
    }

    DatabaseRoleGuard(Environment env, Supplier<DbRoleInspector> inspectorFactory) {
        this.env = env;
        this.inspectorFactory = inspectorFactory;
    }

    @Override
    public void afterPropertiesSet() {
        if (!DeploymentProfiles.isDeployed(env)) {
            return;
        }
        DbRoleInspector inspector = inspectorFactory.get();
        if (!inspector.isPostgres()) {
            throw new IllegalStateException("Deployed profiles require PostgreSQL");
        }
        if (inspector.hasPrivilegedAttributes()) {
            throw new IllegalStateException("The application's database role must not be a superuser or have "
                    + "CREATEROLE, CREATEDB, BYPASSRLS or REPLICATION, directly or through any role it is a member of, "
                    + "nor be a member of a server-file or write-all predefined role");
        }
        if (inspector.ownsSchemaOrTables()) {
            throw new IllegalStateException("The application's database role must not own the schema or its "
                    + "tables; run migrations with FLYWAY_USER");
        }
        if (inspector.canCreateInSchema()) {
            throw new IllegalStateException("The application's database role must not have CREATE on the schema");
        }
    }
}
