package com.claimpulse.user;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of user-service.
 *
 * <p>@SpringBootApplication = @Configuration + @EnableAutoConfiguration + @ComponentScan.
 * The component scan starts at THIS package (com.claimpulse.user), so every class you add
 * must live in it or below it, e.g. com.claimpulse.user.account, com.claimpulse.user.auth.
 */

@SpringBootApplication
public class UserServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserServiceApplication.class, args);
    }
}
