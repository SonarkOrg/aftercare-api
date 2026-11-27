package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review S2 against a real PostgreSQL: privileges reached through a role membership, inherited or NOINHERIT, count.
 * Runs only when {@code AFTERCARE_PG_ADMIN_URL}, {@code AFTERCARE_PG_ADMIN_USER} and {@code AFTERCARE_PG_ADMIN_PASSWORD}
 * name a throwaway superuser (CI service or a local role created for the run); it creates and drops roles and a schema
 * named {@code zz_rv_*} only. One connection, {@code SET ROLE} switches {@code current_user}.
 */
@EnabledIfEnvironmentVariable(named = "AFTERCARE_PG_ADMIN_URL", matches = "jdbc:postgresql:.*")
class JdbcDbRoleInspectorPgTests {

    private static SingleConnectionDataSource ds;
    private static JdbcTemplate jdbc;

    private static final String[] CLEANUP = {
            "reset role",
            "drop schema if exists zz_rv_schema cascade",
            "drop role if exists zz_rv_app_inherit", "drop role if exists zz_rv_app_noinherit",
            "drop role if exists zz_rv_app_clean", "drop role if exists zz_rv_app_writeall",
            "drop role if exists zz_rv_app_creator", "drop role if exists zz_rv_plain", "drop role if exists zz_rv_super", "drop role if exists zz_rv_mig"};

    @BeforeAll
    static void roles() {
        ds = new SingleConnectionDataSource(System.getenv("AFTERCARE_PG_ADMIN_URL"), System.getenv("AFTERCARE_PG_ADMIN_USER"),
                System.getenv("AFTERCARE_PG_ADMIN_PASSWORD"), true);
        jdbc = new JdbcTemplate(ds);
        for (String sql : CLEANUP) {
            jdbc.execute(sql);
        }
        jdbc.execute("create role zz_rv_super superuser nologin");
        jdbc.execute("create role zz_rv_mig nologin createdb");
        jdbc.execute("create schema zz_rv_schema authorization zz_rv_mig");
        jdbc.execute("create table zz_rv_schema.zz_t (id int)");
        jdbc.execute("alter table zz_rv_schema.zz_t owner to zz_rv_mig");
        jdbc.execute("alter role zz_rv_mig nocreatedb");
        jdbc.execute("create role zz_rv_app_inherit nologin inherit");
        jdbc.execute("grant zz_rv_super to zz_rv_app_inherit");
        jdbc.execute("create role zz_rv_app_noinherit nologin noinherit");
        jdbc.execute("grant zz_rv_mig to zz_rv_app_noinherit");
        jdbc.execute("create role zz_rv_app_writeall nologin");
        jdbc.execute("grant pg_write_all_data to zz_rv_app_writeall");
        jdbc.execute("create role zz_rv_app_creator nologin noinherit");
        jdbc.execute("create role zz_rv_app_clean nologin");
        jdbc.execute("grant zz_rv_app_creator to zz_rv_app_clean");
        jdbc.execute("alter role zz_rv_app_creator createrole");
        for (String r : new String[]{"zz_rv_app_inherit", "zz_rv_app_noinherit", "zz_rv_app_writeall", "zz_rv_app_clean"}) {
            jdbc.execute("grant usage on schema zz_rv_schema to " + r);
            jdbc.execute("grant select, insert, update, delete on zz_rv_schema.zz_t to " + r);
        }
        jdbc.execute("create role zz_rv_plain nologin");
    }

    @AfterAll
    static void drop() {
        if (jdbc == null) {
            return;
        }
        for (String sql : CLEANUP) {
            jdbc.execute(sql);
        }
        ds.destroy();
    }

    private static JdbcDbRoleInspector as(String role) {
        jdbc.execute("reset role");
        jdbc.execute("set role " + role);
        jdbc.execute("set search_path to zz_rv_schema");
        return new JdbcDbRoleInspector(ds);
    }

    @Test
    void superuserReachedThroughAnInheritedGrantIsPrivileged() {
        assertTrue(as("zz_rv_app_inherit").hasPrivilegedAttributes());
    }

    @Test
    void ownerReachedThroughANoinheritGrantOwnsTheSchemaAndTables() {
        JdbcDbRoleInspector i = as("zz_rv_app_noinherit");
        assertTrue(i.ownsSchemaOrTables());
    }

    @Test
    void createRoleReachedThroughANoinheritGrantIsPrivileged() {
        assertTrue(as("zz_rv_app_clean").hasPrivilegedAttributes());
    }

    @Test
    void predefinedWriteAllRoleIsPrivileged() {
        assertTrue(as("zz_rv_app_writeall").hasPrivilegedAttributes());
    }

    @Test
    void aPlainDmlRolePasses() {
        jdbc.execute("reset role");
        jdbc.execute("grant usage on schema zz_rv_schema to zz_rv_plain");
        jdbc.execute("grant select on zz_rv_schema.zz_t to zz_rv_plain");
        JdbcDbRoleInspector i = as("zz_rv_plain");
        assertTrue(i.isPostgres());
        assertFalse(i.hasPrivilegedAttributes());
        assertFalse(i.ownsSchemaOrTables());
        assertFalse(i.canCreateInSchema());
        jdbc.execute("reset role");
        jdbc.execute("revoke all on zz_rv_schema.zz_t from zz_rv_plain");
        jdbc.execute("revoke usage on schema zz_rv_schema from zz_rv_plain");
    }
}
