package com.aftercare.aftercareapi.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DatabaseRoleGuardTests {

    private static MockEnvironment env(String profile) {
        MockEnvironment e = new MockEnvironment();
        e.setActiveProfiles(profile);
        return e;
    }

    private static DbRoleInspector clean() {
        DbRoleInspector i = mock(DbRoleInspector.class);
        when(i.isPostgres()).thenReturn(true);
        return i;
    }

    private static void run(String profile, DbRoleInspector i) {
        new DatabaseRoleGuard(env(profile), () -> i).afterPropertiesSet();
    }

    @Test
    void cleanRolePasses() {
        assertThatCode(() -> run("prod", clean())).doesNotThrowAnyException();
    }

    @Test
    void privilegedRoleFails() {
        DbRoleInspector i = clean();
        when(i.hasPrivilegedAttributes()).thenReturn(true);
        assertThatThrownBy(() -> run("prod", i)).hasMessageContaining("must not be a superuser");
    }

    @Test
    void ownerFails() {
        DbRoleInspector i = clean();
        when(i.ownsSchemaOrTables()).thenReturn(true);
        assertThatThrownBy(() -> run("staging", i)).hasMessageContaining("must not own the schema");
    }

    @Test
    void createOnSchemaFails() {
        DbRoleInspector i = clean();
        when(i.canCreateInSchema()).thenReturn(true);
        assertThatThrownBy(() -> run("qa", i)).hasMessageContaining("must not have CREATE");
    }

    @Test
    void deployedWithH2Fails() {
        DbRoleInspector i = mock(DbRoleInspector.class);
        when(i.isPostgres()).thenReturn(false);
        assertThatThrownBy(() -> run("dev", i)).hasMessage("Deployed profiles require PostgreSQL");
    }

    @Test
    void localAndTestNeverInspect() {
        for (String p : new String[] {"local", "test"}) {
            DbRoleInspector i = mock(DbRoleInspector.class);
            run(p, i);
            verifyNoInteractions(i);
        }
    }
}
