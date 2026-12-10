package com.euroflow.shipment.api;

import com.euroflow.shipment.application.DuplicateShipmentException;
import com.euroflow.shipment.application.ShipmentNotFoundException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(
            MethodArgumentNotValidException exception) {

        Map<String, String> errors = new LinkedHashMap<>();

        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error ->
                        errors.putIfAbsent(
                                error.getField(),
                                error.getDefaultMessage()
                        )
                );

        ProblemDetail problem = createProblem(
                HttpStatus.BAD_REQUEST,
                "Validation Error",
                "Request validation failed"
        );

        problem.setProperty("errors", errors);

        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleMalformedRequest(
            HttpMessageNotReadableException exception) {

        return createProblem(
                HttpStatus.BAD_REQUEST,
                "Invalid Request",
                "Malformed request or unsupported shipment action"
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleInvalidArgument(
            IllegalArgumentException exception) {

        return createProblem(
                HttpStatus.BAD_REQUEST,
                "Invalid Shipment Data",
                "Shipment data is invalid"
        );
    }

    @ExceptionHandler(ShipmentNotFoundException.class)
    public ProblemDetail handleNotFound(
            ShipmentNotFoundException exception) {

        return createProblem(
                HttpStatus.NOT_FOUND,
                "Shipment Not Found",
                "The requested shipment does not exist"
        );
    }

    @ExceptionHandler(DuplicateShipmentException.class)
    public ProblemDetail handleDuplicate(
            DuplicateShipmentException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Duplicate Shipment",
                "A shipment already exists for this order"
        );
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleInvalidState(
            IllegalStateException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Invalid Shipment State",
                "Operation conflicts with the current shipment state"
        );
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleConcurrentModification(
            OptimisticLockingFailureException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Concurrent Modification Conflict",
                "Retrieve the latest shipment version and retry"
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(
            DataIntegrityViolationException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Data Integrity Conflict",
                "Shipment operation conflicts with stored data"
        );
    }

    private ProblemDetail createProblem(
            HttpStatus status,
            String title,
            String detail) {

        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(status, detail);

        problem.setTitle(title);

        return problem;
    }
}
