package com.aftercare.aftercareapi.config;

/** Reads the facts about the application's own database role; the decision logic lives in {@link DatabaseRoleGuard}. */
public interface DbRoleInspector {

    boolean isPostgres();

    /** Superuser, CREATEROLE, CREATEDB, BYPASSRLS or REPLICATION, or a server-file/write-all predefined role, held directly or through ANY membership (inherited or not). */
    boolean hasPrivilegedAttributes();

    /** Owns (directly or through any granted role, inherited or not) the current schema or any table in it. */
    boolean ownsSchemaOrTables();

    boolean canCreateInSchema();
}
