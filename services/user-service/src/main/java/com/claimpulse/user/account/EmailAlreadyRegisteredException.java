package com.claimpulse.user.account;

import com.claimpulse.user.common.ConflictException;

public class EmailAlreadyRegisteredException extends ConflictException {

    /** @param cause the constraint violation when the database caught it, null when our own check did */
    public EmailAlreadyRegisteredException(Throwable cause) {
        super("email-already-registered", "An account with this email already exists.", cause);
    }
}
