package com.leogouchon.hubscore.common.config;

import com.leogouchon.hubscore.common.dto.ApiErrorResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.exception.InactiveKickerMatchAccessCodeException;
import com.leogouchon.hubscore.kicker_match_service.exception.InvalidKickerMatchAccessCodeException;
import com.leogouchon.hubscore.kicker_match_service.exception.KickerLiveMatchAlreadyExistsException;
import com.leogouchon.hubscore.kicker_match_service.exception.KickerMatchAccessCodeAlreadyExistsException;
import com.leogouchon.hubscore.player_service.exception.PlayerInUseException;
import com.leogouchon.hubscore.player_service.exception.PlayerNotFoundException;
import com.leogouchon.hubscore.user_service.exception.InvalidProvisioningSecretException;
import com.leogouchon.hubscore.user_service.exception.UserNotFoundException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.InvalidPropertyException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String VALIDATION_FAILED = "Validation failed";

    // Every Spring MVC exception ends here: replace Spring's ProblemDetail with the common format (ADR 0006).
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        Object errorBody = body instanceof ApiErrorResponseDTO ? body : new ApiErrorResponseDTO(messageOf(ex, statusCode));
        return super.handleExceptionInternal(ex, errorBody, headers, statusCode, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), messageOf(fieldError));
        }
        return handleExceptionInternal(ex, new ApiErrorResponseDTO(VALIDATION_FAILED, errors), headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            if (result instanceof ParameterErrors parameterErrors && parameterErrors.hasFieldErrors()) {
                // a @Valid object validated with the other parameters: report its fields, as for a request body
                for (FieldError fieldError : parameterErrors.getFieldErrors()) {
                    errors.putIfAbsent(fieldError.getField(), messageOf(fieldError));
                }
                continue;
            }
            List<MessageSourceResolvable> resolvableErrors = result.getResolvableErrors();
            if (!resolvableErrors.isEmpty()) {
                errors.putIfAbsent(result.getMethodParameter().getParameterName(),
                        resolvableErrors.get(0).getDefaultMessage());
            }
        }
        return handleExceptionInternal(ex, new ApiErrorResponseDTO(VALIDATION_FAILED, errors), headers, status, request);
    }

    // A binding failure carries the conversion error (Java type and rejected value): never echo it.
    private static String messageOf(FieldError fieldError) {
        return fieldError.isBindingFailure() ? "Invalid value" : fieldError.getDefaultMessage();
    }

    // Never echo the rejected value.
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String name = ex instanceof MethodArgumentTypeMismatchException mismatch ? mismatch.getName() : ex.getPropertyName();
        ApiErrorResponseDTO body = new ApiErrorResponseDTO("Invalid value for parameter '" + name + "'");
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    @ExceptionHandler({
            InvalidKickerMatchAccessCodeException.class,
            InactiveKickerMatchAccessCodeException.class
    })
    public ResponseEntity<ApiErrorResponseDTO> handleKickerMatchAccessCodeException(
            RuntimeException e, HttpServletRequest request) {
        // one message for both causes, so a caller cannot tell an unknown code from an inactive one; never log the code
        String reason = e instanceof InactiveKickerMatchAccessCodeException ? "inactive" : "unknown";
        log.warn("Rejected access code (reason={}) from {}", reason, request.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiErrorResponseDTO("Invalid access code"));
    }

    @ExceptionHandler(KickerMatchAccessCodeAlreadyExistsException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleKickerMatchAccessCodeAlreadyExistsException(
            KickerMatchAccessCodeAlreadyExistsException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiErrorResponseDTO(e.getMessage()));
    }

    @ExceptionHandler(KickerLiveMatchAlreadyExistsException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleKickerLiveMatchAlreadyExistsException(
            KickerLiveMatchAlreadyExistsException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiErrorResponseDTO(e.getMessage()));
    }

    @ExceptionHandler(PlayerNotFoundException.class)
    public ResponseEntity<ApiErrorResponseDTO> handlePlayerNotFoundException(PlayerNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiErrorResponseDTO(e.getMessage()));
    }

    @ExceptionHandler(PlayerInUseException.class)
    public ResponseEntity<ApiErrorResponseDTO> handlePlayerInUseException(PlayerInUseException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiErrorResponseDTO(e.getMessage()));
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleUserNotFoundException(UserNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiErrorResponseDTO(e.getMessage()));
    }

    @ExceptionHandler(InvalidProvisioningSecretException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleInvalidProvisioningSecretException(
            InvalidProvisioningSecretException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiErrorResponseDTO(e.getMessage()));
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleEntityNotFoundException(EntityNotFoundException e) {
        String message = e.getMessage() == null || e.getMessage().isBlank()
                ? "Resource not found"
                : e.getMessage();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiErrorResponseDTO(message));
    }

    // Validation run by a service rather than by Spring MVC (the provisioning body, checked after its secret).
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleConstraintViolationException(ConstraintViolationException e) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (ConstraintViolation<?> violation : e.getConstraintViolations()) {
            errors.putIfAbsent(violation.getPropertyPath().toString(), violation.getMessage());
        }
        return ResponseEntity.badRequest().body(new ApiErrorResponseDTO(VALIDATION_FAILED, errors));
    }

    // A request parameter that cannot be bound, such as a list index past the binder's auto-grow limit
    // (groups[100000]): a client error, not a server one. Never echo the rejected value.
    @ExceptionHandler(InvalidPropertyException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleInvalidPropertyException(InvalidPropertyException e) {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponseDTO("Invalid value for parameter '" + e.getPropertyName() + "'"));
    }

    // Raised by entity and service invariants, with a message written for the client.
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleIllegalArgumentException(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new ApiErrorResponseDTO(e.getMessage()));
    }

    // The database message is kept out of the response and the logs: it may hold SQL and a submitted value.
    @ExceptionHandler({DataIntegrityViolationException.class, ObjectOptimisticLockingFailureException.class})
    public ResponseEntity<ApiErrorResponseDTO> handleConflictException(RuntimeException e) {
        log.warn("Database conflict ({})", e.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiErrorResponseDTO("Conflict"));
    }

    // Access refusals are never translated here: rethrown, so that Spring Security answers 401 or 403 (ADR 0006).
    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    public void rethrowSecurityException(RuntimeException e) {
        throw e;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponseDTO> handleUnexpectedException(Exception e) {
        log.error("Unexpected error", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiErrorResponseDTO("Unexpected error"));
    }

    private static String messageOf(Exception ex, HttpStatusCode statusCode) {
        if (ex instanceof ResponseStatusException responseStatus
                && responseStatus.getReason() != null && !responseStatus.getReason().isBlank()) {
            return responseStatus.getReason();
        }
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        return status != null ? status.getReasonPhrase() : "Unexpected error";
    }
}
