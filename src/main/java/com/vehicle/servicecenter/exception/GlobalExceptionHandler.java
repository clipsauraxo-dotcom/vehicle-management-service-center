package com.vehicle.servicecenter.exception;

import com.vehicle.servicecenter.config.GlobalModelAdvice;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final GlobalModelAdvice globalModelAdvice;

    public GlobalExceptionHandler(GlobalModelAdvice globalModelAdvice) {
        this.globalModelAdvice = globalModelAdvice;
    }

    private boolean isApiRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String accept = request.getHeader("Accept");
        return uri.startsWith("/api/") || (accept != null && accept.contains("application/json"));
    }

    private ResponseEntity<Map<String, Object>> jsonError(HttpStatus status, String message, HttpServletRequest req, Map<String, String> fieldErrors) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        body.put("path", req.getRequestURI());
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            body.put("fieldErrors", fieldErrors);
        }
        return ResponseEntity.status(status).body(body);
    }

    private ModelAndView htmlError(String viewName, HttpStatus status, String title, String message, HttpServletRequest req) {
        ModelAndView mav = new ModelAndView(viewName);
        mav.setStatus(status);
        mav.addObject("statusCode", status.value());
        mav.addObject("errorTitle", title);
        mav.addObject("errorMessage", message);
        mav.addObject("currentUri", req != null && req.getRequestURI() != null ? req.getRequestURI() : "");
        try {
            mav.addObject("navCategories", globalModelAdvice.navCategories());
            mav.addObject("currentUser", globalModelAdvice.currentUser());
            mav.addObject("unreadNotifications", globalModelAdvice.unreadNotifications());
            mav.addObject("brandName", globalModelAdvice.brandName());
        } catch (Exception ignored) {
            mav.addObject("navCategories", Collections.emptyList());
            mav.addObject("unreadNotifications", 0L);
            mav.addObject("brandName", "AutoCare Pro");
        }
        return mav;
    }

    @ExceptionHandler({ResourceNotFoundException.class, NoResourceFoundException.class})
    public Object handleNotFound(Exception ex, HttpServletRequest req) {
        if (isApiRequest(req)) {
            return jsonError(HttpStatus.NOT_FOUND, ex.getMessage(), req, null);
        }
        return htmlError("error/404", HttpStatus.NOT_FOUND, "Page Not Found", ex.getMessage(), req);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public Object handleAccessDenied(AccessDeniedException ex, HttpServletRequest req) {
        if (isApiRequest(req)) {
            return jsonError(HttpStatus.FORBIDDEN, "You do not have permission to access this resource.", req, null);
        }
        return htmlError("error/403", HttpStatus.FORBIDDEN, "Access Denied", "You do not have permission to access this resource.", req);
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public Object handleDuplicate(DuplicateResourceException ex, HttpServletRequest req) {
        if (isApiRequest(req)) {
            return jsonError(HttpStatus.CONFLICT, ex.getMessage(), req, null);
        }
        return htmlError("error/error", HttpStatus.CONFLICT, "Duplicate Record", ex.getMessage(), req);
    }

    @ExceptionHandler(BusinessException.class)
    public Object handleBusiness(BusinessException ex, HttpServletRequest req) {
        if (isApiRequest(req)) {
            return jsonError(HttpStatus.BAD_REQUEST, ex.getMessage(), req, null);
        }
        return htmlError("error/error", HttpStatus.BAD_REQUEST, "Operation Not Allowed", ex.getMessage(), req);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Object handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        Map<String, String> errors = new HashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            errors.put(fe.getField(), fe.getDefaultMessage());
        }
        if (isApiRequest(req)) {
            return jsonError(HttpStatus.BAD_REQUEST, "Validation failed. Please check the submitted fields.", req, errors);
        }
        return htmlError("error/error", HttpStatus.BAD_REQUEST, "Validation Error", "Please check the submitted fields and try again.", req);
    }

    @ExceptionHandler(Exception.class)
    public Object handleGeneric(Exception ex, HttpServletRequest req) {
        log.error("Unhandled exception on {}: {}", req.getRequestURI(), ex.getMessage(), ex);
        if (isApiRequest(req)) {
            return jsonError(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected server error occurred.", req, null);
        }
        return htmlError("error/error", HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected Error", "Something went wrong. Please try again or contact the administrator.", req);
    }
}
