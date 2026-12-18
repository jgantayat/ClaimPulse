package com.claimpulse.user.account;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j                        // private static final Logger log = LoggerFactory.getLogger(AccountService.class);
@Service
@RequiredArgsConstructor      // constructor for the three final fields; Spring injects through it
public class AccountService {

    /** Least privilege: everyone starts here, and only an admin can grant more (a later day). */
    static final RoleName DEFAULT_ROLE = RoleName.EXAMINER;

    /** The constraint name from V1__users.sql. */
    private static final String EMAIL_UNIQUE_CONSTRAINT = "users_email_uk";

    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;

    /**
     * Creates the user and its role in one transaction: both rows or neither.
     * Any RuntimeException thrown from here rolls the transaction back.
     */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = User.normalizeEmail(request.email());

        // Courtesy check: a clean answer without the slow hash. NOT the guarantee (see below).
        if (users.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException(null);
        }

        Role defaultRole = roles.findByName(DEFAULT_ROLE)
                .orElseThrow(() -> new IllegalStateException("Role " + DEFAULT_ROLE + " is missing. Did V1 run?"));

        User user = new User(email, passwordEncoder.encode(request.password()), request.fullName());
        user.grant(defaultRole);

        try {
            // saveAndFlush, not save: save() would delay the INSERT until commit, AFTER this
            // method has returned, and the catch block below would never see the violation.
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            if (violates(e, EMAIL_UNIQUE_CONSTRAINT)) {
                throw new EmailAlreadyRegisteredException(e);   // another request won the race
            }
            throw e;   // some other constraint: that's a bug, so let it become a 500
        }

        log.info("Registered user {}", user.getId());   // the ID, never the email: logs aren't a user directory
        return UserResponse.from(user);
    }

    /** Looks through the causes for Hibernate's exception, which knows the constraint's name. */
    private static boolean violates(Throwable e, String constraintName) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return constraintName.equals(violation.getConstraintName());
            }
        }
        return false;
    }
}
