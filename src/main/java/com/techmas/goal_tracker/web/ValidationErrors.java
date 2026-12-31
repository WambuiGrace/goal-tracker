package com.techmas.goal_tracker.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.Map;

// Turns a failed @Valid into a 400 that says what's wrong:
//   { "status": 400, "detail": "Some fields need fixing", "errors": { "title": "title can't be empty" } }

// @RestControllerAdvice: this class handles errors for our controllers,
// so we write this once instead of in every controller.
// annotations = RestController.class: only the API's controllers. Web pages
// get Spring Boot's error page instead of JSON.
// "extends ResponseEntityExceptionHandler": start from Spring's own error
// handling, and only replace the one part we want to improve.
@RestControllerAdvice(annotations = RestController.class)
public class ValidationErrors extends ResponseEntityExceptionHandler {

    // Spring calls this method whenever a @Valid check fails.
    // @Override means we are replacing Spring's version of it with ours.
    // "ex" holds the details of what went wrong.
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

        // Collect the broken rules as: field name → message.
        // For example: "title" → "title can't be empty".
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                // putIfAbsent keeps only the first message for each field.
                .forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));

        // ProblemDetail is Spring's standard shape for an error answer.
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Some fields need fixing");

        // Add our list of broken rules to it, under the name "errors".
        problem.setProperty("errors", errors);

        // Send it back with status 400 Bad Request.
        return ResponseEntity.badRequest().body(problem);
    }
}