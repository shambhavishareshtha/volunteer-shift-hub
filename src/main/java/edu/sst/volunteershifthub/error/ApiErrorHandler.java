package edu.sst.volunteershifthub.error;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.*;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiErrorHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiErrorHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> handleApi(ApiException error, HttpServletResponse response) {
        if (error.status() == HttpStatus.UNAUTHORIZED) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        return ResponseEntity.status(error.status()).contentType(MediaType.APPLICATION_JSON)
                .body(ErrorResponse.of(error.status().value(), error.code(), error.getMessage()));
    }

    @ExceptionHandler(MultipartException.class)
    ResponseEntity<ErrorResponse> handleMultipart(MultipartException error, HttpServletRequest request,
                                                   HttpServletResponse response) {
        if (missingMultipartBoundary(request.getContentType())) {
            return handleApi(ApiException.badInput("Multipart form data requires a valid boundary."), response);
        }
        return unexpected(error);
    }

    private boolean missingMultipartBoundary(String contentType) {
        if (contentType == null) {
            return false;
        }
        try {
            MediaType type = MediaType.parseMediaType(contentType);
            String boundary = type.getParameter("boundary");
            return MediaType.MULTIPART_FORM_DATA.includes(type)
                    && (!StringUtils.hasText(boundary) || "\"\"".equals(boundary));
        } catch (InvalidMediaTypeException error) {
            return true;
        }
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ErrorResponse> handleConstraint(DataIntegrityViolationException error) {
        if (error.getCause() instanceof ConstraintViolationException violation
                && violation.getConstraintName() != null) {
            ApiException known = switch (violation.getConstraintName()) {
                case "uq_account_email", "uq_profile_email" ->
                        ApiException.conflict("EMAIL_IN_USE", "The email is already in use.");
                case "uq_profile_account" ->
                        ApiException.conflict("PROFILE_EXISTS", "This organizer already has a profile.");
                case "uq_signup_active" ->
                        ApiException.conflict("DUPLICATE_SIGNUP", "You already have a confirmed sign-up.");
                default -> null;
            };
            if (known != null) {
                return ResponseEntity.status(409).contentType(MediaType.APPLICATION_JSON).body(ErrorResponse.of(409, known.code(), known.getMessage()));
            }
        }
        return unexpected(error);
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    ResponseEntity<ErrorResponse> handleLockConflict() {
        return ResponseEntity.status(409).contentType(MediaType.APPLICATION_JSON)
                .body(ErrorResponse.of(409, "RESOURCE_BUSY", "The resource is busy. Retry the request."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception error) {
        // Exception messages and stack traces can contain SQL, credentials, or payload values.
        log.error("Unhandled request failure ({})", error.getClass().getSimpleName());
        return ResponseEntity.internalServerError().contentType(MediaType.APPLICATION_JSON)
                .body(ErrorResponse.of(500, "INTERNAL_ERROR", "The request could not be completed."));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException error,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ErrorResponse.FieldIssue> details = error.getBindingResult().getFieldErrors().stream()
                .map(field -> new ErrorResponse.FieldIssue(field.getField(), field.getDefaultMessage()))
                .toList();
        return handleExceptionInternal(error, invalid(details), headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException error,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            return handleExceptionInternal(error, null, headers, status, request);
        }
        List<ErrorResponse.FieldIssue> details = error.getParameterValidationResults().stream()
                .flatMap(parameter -> parameter.getResolvableErrors().stream().map(issue ->
                        new ErrorResponse.FieldIssue(parameter.getMethodParameter().getParameterName(),
                                issue.getDefaultMessage())))
                .toList();
        return handleExceptionInternal(error, invalid(details), headers, status, request);
    }

    private ErrorResponse invalid(List<ErrorResponse.FieldIssue> details) {
        return new ErrorResponse(400, "INVALID_INPUT", "Request validation failed.",
                CorrelationFilter.currentId(), details);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception error, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        int value = status.value();
        Object safeBody = body;
        if (safeBody == null) {
            safeBody = switch (value) {
                case 400 -> ErrorResponse.of(value, "INVALID_INPUT", "Malformed or invalid request.");
                case 404 -> ErrorResponse.of(value, "NOT_FOUND", "The resource was not found.");
                case 405 -> ErrorResponse.of(value, "METHOD_NOT_ALLOWED", "HTTP method is not supported.");
                case 413 -> ErrorResponse.of(value, "PAYLOAD_TOO_LARGE", "The upload exceeds the permitted size.");
                case 415 -> ErrorResponse.of(value, "UNSUPPORTED_MEDIA_TYPE", "Content type is not supported.");
                default -> ErrorResponse.of(value, "REQUEST_FAILED", "The request could not be completed.");
            };
        }
        if (status.is5xxServerError()) {
            log.error("MVC request failure ({})", error.getClass().getSimpleName());
        }
        HttpHeaders safeHeaders = new HttpHeaders();
        safeHeaders.putAll(headers);
        safeHeaders.setContentType(MediaType.APPLICATION_JSON);
        return super.handleExceptionInternal(error, safeBody, safeHeaders, status, request);
    }
}
