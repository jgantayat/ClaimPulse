package com.claimpulse.user.account;

import com.claimpulse.user.common.MaxUtf8Bytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /api/v1/auth/register. The size limits match the columns in V1__users.sql. */
public record RegisterRequest(

        @NotBlank
        @Email
        @Size(max = 254, message = "must be at most {max} characters long")
        String email,

        @NotBlank
        @Size(min = 12, message = "must be at least {min} characters long")
        @MaxUtf8Bytes(72)                 // BCrypt's limit
        String password,

        @NotBlank
        @Size(max = 120, message = "must be at most {max} characters long")
        String fullName) {

    /** A record's generated toString() prints every component. One careless log line would leak the password. */
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", password=***, fullName=" + fullName + "]";
    }
}
