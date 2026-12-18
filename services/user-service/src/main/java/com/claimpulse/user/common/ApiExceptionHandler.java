package com.claimpulse.user.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;
import java.util.Comparator;
import java.util.List;

/**
 * The only place in this service that turns exceptions into HTTP responses.
 *
 * <p>The parent class already renders Spring MVC's own errors (malformed JSON, wrong method,
 * unknown URL, unsupported media type...) as ProblemDetail. We add our own cases.
 * When several handlers match, Spring picks the most specific exception type.
 */
@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    /** A URN is a name, not a link: nobody expects to open it in a browser. */
    private static final String TYPE_PREFIX = "urn:claimpulse:problem:";

    /** One entry of "errors". Never add the rejected value: it could be a password. */
    public record FieldViolation(String field, String message) {
    }

    /** @Valid failed → 400, with every wrong field at once, not just the first. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

        List<FieldViolation> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldViolation(error.getField(), error.getDefaultMessage()))
                .sorted(Comparator.comparing(FieldViolation::field).thenComparing(FieldViolation::message))
                .toList();   // sorted: validators run in no fixed order, and clients like stable output

        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "validation-failed", "One or more fields are invalid.");
        body.setProperty("errors", errors);   // rendered as a top-level JSON field
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException ex) {
        return problem(HttpStatus.CONFLICT, ex.getCode(), ex.getMessage());
    }

    /** @Version mismatch: someone else saved this row first (Day 5, aStaleCopyLosesTheRace...). */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail handleStaleUpdate(OptimisticLockingFailureException ex) {
        return problem(HttpStatus.CONFLICT, "concurrent-update",
                "Someone else changed this record. Reload it and try again.");
    }

    /**
     * Everything we didn't expect is a bug or an outage → 500.
     * Full details go to the log; the client gets nothing it could learn from.
     */
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error",
                "Something went wrong on our side.");
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);   // title = "Conflict", "Bad Request"...
        problem.setType(URI.create(TYPE_PREFIX + code));
        return problem;
    }
}
