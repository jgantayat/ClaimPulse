package com.claimpulse.user.support;

import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * JPA slice against a real PostgreSQL 17 in a container.
 *
 * <ul>
 *   <li>@DataJpaTest: JPA beans only, Flyway runs, every test method rolls back</li>
 *   <li>@AutoConfigureTestDatabase(replace = NONE): don't swap our DataSource for an
 *       embedded one. Written out so the intent is visible, whatever the default is.</li>
 *   <li>@Import: the shared container from PostgresContainerConfig</li>
 *   <li>@ActiveProfiles("test"): loads application-test.yml</li>
 * </ul>
 *
 * The name deliberately does NOT end in "IT" or "Test", so neither Failsafe nor
 * Surefire mistakes this annotation for a test class.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresContainerConfig.class)
@ActiveProfiles("test")
public @interface PostgresJpaSlice {
}
