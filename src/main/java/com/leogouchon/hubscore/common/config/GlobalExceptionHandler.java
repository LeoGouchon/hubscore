package com.leogouchon.hubscore.common.config;

import com.leogouchon.hubscore.common.dto.ApiErrorResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.exception.InactiveKickerMatchAccessCodeException;
import com.leogouchon.hubscore.kicker_match_service.exception.InvalidKickerMatchAccessCodeException;
import com.leogouchon.hubscore.kicker_match_service.exception.KickerMatchAccessCodeAlreadyExistsException;
import com.leogouchon.hubscore.player_service.exception.PlayerNotFoundException;
import com.leogouchon.hubscore.user_service.exception.UserNotFoundException;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleValidationException(MethodArgumentNotValidException e) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : e.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }

        return ResponseEntity.badRequest().body(new ApiErrorResponseDTO("Validation failed", errors));
    }

    @ExceptionHandler({
            InvalidKickerMatchAccessCodeException.class,
            InactiveKickerMatchAccessCodeException.class
    })
    public ResponseEntity<ApiErrorResponseDTO> handleKickerMatchAccessCodeException(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiErrorResponseDTO(e.getMessage()));
    }

    @ExceptionHandler(KickerMatchAccessCodeAlreadyExistsException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleKickerMatchAccessCodeAlreadyExistsException(
            KickerMatchAccessCodeAlreadyExistsException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiErrorResponseDTO(e.getMessage()));
    }

    @ExceptionHandler(PlayerNotFoundException.class)
    public ResponseEntity<ApiErrorResponseDTO> handlePlayerNotFoundException(PlayerNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiErrorResponseDTO(e.getMessage()));
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleUserNotFoundException(UserNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiErrorResponseDTO(e.getMessage()));
    }

    // Targeted handler until this class extends ResponseEntityExceptionHandler (see tech debt): never echo the value.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleMethodArgumentTypeMismatchException(
            MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponseDTO("Invalid value for parameter '" + e.getName() + "'"));
    }

    // Access refusals are never translated here: rethrown, so that Spring Security answers 401 or 403 (ADR 0006).
    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    public void rethrowSecurityException(RuntimeException e) {
        throw e;
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleRuntimeException(RuntimeException e) {
        String message = e.getMessage() == null || e.getMessage().isBlank()
                ? "Unexpected error"
                : e.getMessage();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ApiErrorResponseDTO(message));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleResponseStatusException(ResponseStatusException e) {
        String message = e.getReason() == null || e.getReason().isBlank()
                ? e.getStatusCode().toString()
                : e.getReason();
        return ResponseEntity.status(e.getStatusCode()).body(new ApiErrorResponseDTO(message));
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ApiErrorResponseDTO> handleEntityNotFoundException(EntityNotFoundException e) {
        String message = e.getMessage() == null || e.getMessage().isBlank()
                ? "Resource not found"
                : e.getMessage();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiErrorResponseDTO(message));
    }
}
