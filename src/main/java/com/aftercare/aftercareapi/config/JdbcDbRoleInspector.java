package com.aftercare.aftercareapi.config;

import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

/** Postgres implementation of {@link DbRoleInspector}. */
public class JdbcDbRoleInspector implements DbRoleInspector {

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;

    public JdbcDbRoleInspector(DataSource dataSource) {
        this.dataSource = dataSource;
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public boolean isPostgres() {
        try (Connection c = dataSource.getConnection()) {
            return "PostgreSQL".equalsIgnoreCase(c.getMetaData().getDatabaseProductName());
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot inspect the database role", e);
        }
    }

    /**
     * Role attributes are not inherited, but any role the app is a MEMBER of (with or without INHERIT) can be reached by
     * {@code SET ROLE}, so every such role counts, including the predefined roles that open the server's files or
     * programs or write every table (review S2).
     */
    @Override
    public boolean hasPrivilegedAttributes() {
        return flag("select coalesce(bool_or(r.rolsuper or r.rolcreaterole or r.rolcreatedb or r.rolbypassrls "
                + "or r.rolreplication or r.rolname in ('pg_execute_server_program', 'pg_read_server_files', "
                + "'pg_write_server_files', 'pg_write_all_data')), false) "
                + "from pg_roles r where pg_has_role(current_user, r.oid, 'MEMBER')");
    }

    @Override
    public boolean ownsSchemaOrTables() {
        Integer schemas = jdbc.queryForObject("select count(*) from pg_namespace n "
                + "where n.nspname = current_schema() and pg_has_role(current_user, n.nspowner, 'MEMBER')",
                Integer.class);
        Integer tables = jdbc.queryForObject("select count(*) from pg_class c "
                + "join pg_namespace n on n.oid = c.relnamespace "
                + "where n.nspname = current_schema() and pg_has_role(current_user, c.relowner, 'MEMBER')",
                Integer.class);
        return (schemas != null && schemas > 0) || (tables != null && tables > 0);
    }

    @Override
    public boolean canCreateInSchema() {
        return flag("select has_schema_privilege(current_user, current_schema(), 'CREATE')");
    }

    private boolean flag(String sql) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class));
    }
}
