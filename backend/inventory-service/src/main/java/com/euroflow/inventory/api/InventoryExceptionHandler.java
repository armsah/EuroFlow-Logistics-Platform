package com.euroflow.inventory.api;

import com.euroflow.inventory.application.DuplicateInventoryItemException;
import com.euroflow.inventory.application.InventoryItemNotFoundException;
import com.euroflow.inventory.domain.InsufficientStockException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class InventoryExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(
            MethodArgumentNotValidException exception) {

        Map<String, String> errors = new LinkedHashMap<>();

        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error ->
                        errors.put(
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

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleInvalidArgument(
            IllegalArgumentException exception) {

        return createProblem(
                HttpStatus.BAD_REQUEST,
                "Invalid Inventory Data",
                "The supplied inventory data is invalid"
        );
    }

    @ExceptionHandler(InventoryItemNotFoundException.class)
    public ProblemDetail handleNotFound(
            InventoryItemNotFoundException exception) {

        return createProblem(
                HttpStatus.NOT_FOUND,
                "Inventory Not Found",
                "The requested inventory item was not found"
        );
    }

    @ExceptionHandler(DuplicateInventoryItemException.class)
    public ProblemDetail handleDuplicate(
            DuplicateInventoryItemException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Duplicate Inventory Item",
                "The SKU already exists for this tenant"
        );
    }

    @ExceptionHandler(InsufficientStockException.class)
    public ProblemDetail handleInsufficientStock(
            InsufficientStockException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Insufficient Stock",
                "Available stock cannot satisfy the request"
        );
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleInvalidState(
            IllegalStateException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Inventory State Conflict",
                "Operation conflicts with the current inventory state"
        );
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleConcurrentModification(
            OptimisticLockingFailureException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Concurrent Modification Conflict",
                "Retrieve the latest inventory state and retry"
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleIntegrityViolation(
            DataIntegrityViolationException exception) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Inventory Data Conflict",
                "The operation violates an inventory data constraint"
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
