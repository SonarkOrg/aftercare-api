package com.aftercare.aftercareapi.Models;

import org.hibernate.engine.spi.ManagedEntity;
import org.hibernate.engine.spi.SelfDirtinessTracker;
import org.hibernate.engine.spi.PersistentAttributeInterceptable;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PRIV-A-47: Patient basic fields are lazy and dirty-tracked only because the build runs the Hibernate bytecode
 * enhancer (pom.xml, hibernate-enhance-maven-plugin). A plugin or version drift that silently skipped enhancement
 * would change the loading behaviour of the patient file (and the number of SQL statements the desk tests pin), so the
 * enhancement is asserted explicitly instead of being inferred from other tests.
 */
class PatientLazyFieldsTests {

    @Test
    void patientIsEnhancedForLazyLoadingDirtyTrackingAndManagedState() {
        assertTrue(PersistentAttributeInterceptable.class.isAssignableFrom(Patient.class),
                "Patient must be enhanced for lazy attribute loading (enableLazyInitialization)");
        assertTrue(SelfDirtinessTracker.class.isAssignableFrom(Patient.class),
                "Patient must be enhanced for dirty tracking (enableDirtyTracking)");
        assertTrue(ManagedEntity.class.isAssignableFrom(Patient.class),
                "Patient must be enhanced as a managed entity");
    }

    @Test
    void enhancedPatientCarriesTheInterceptorAccessors() {
        boolean hasInterceptorAccessor = Arrays.stream(Patient.class.getMethods())
                .map(Method::getName).anyMatch("$$_hibernate_getInterceptor"::equals);
        assertTrue(hasInterceptorAccessor, "the enhancer adds $$_hibernate_getInterceptor to Patient");
    }
}
