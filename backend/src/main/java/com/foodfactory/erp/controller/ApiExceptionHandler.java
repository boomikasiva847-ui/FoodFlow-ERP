package com.foodfactory.erp.controller;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
@RestControllerAdvice
public class ApiExceptionHandler {
 @ExceptionHandler(IllegalArgumentException.class) ResponseEntity<Map<String,Object>> badRequest(IllegalArgumentException ex){return ResponseEntity.badRequest().body(Map.of("error",safe(ex)));}
 @ExceptionHandler(IllegalStateException.class) ResponseEntity<Map<String,Object>> conflict(IllegalStateException ex){return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error",safe(ex)));}
 @ExceptionHandler(AccessDeniedException.class) ResponseEntity<Map<String,Object>> denied(AccessDeniedException ex){return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error","You do not have permission to perform this action."));}
 @ExceptionHandler(ResponseStatusException.class) ResponseEntity<Map<String,Object>> status(ResponseStatusException ex){return ResponseEntity.status(ex.getStatusCode()).body(Map.of("error",safe(ex)));}
 @ExceptionHandler(DataIntegrityViolationException.class) ResponseEntity<Map<String,Object>> duplicate(DataIntegrityViolationException ex){return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error","This record conflicts with an existing record or required relationship."));}
 @ExceptionHandler(Exception.class) ResponseEntity<Map<String,Object>> server(Exception ex){return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error","Unexpected server error. Check the backend log for details."));}
 private String safe(Exception ex){return ex.getMessage()==null?"Operation could not be completed":ex.getMessage();}
}
