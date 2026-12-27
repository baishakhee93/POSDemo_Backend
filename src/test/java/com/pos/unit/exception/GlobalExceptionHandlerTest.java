package com.pos.unit.exception;

import com.pos.exception.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handlesNotFoundBadRequestAndConflict() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/products/99");

        ResponseEntity<GlobalExceptionHandler.ApiError> notFound =
                handler.handleNotFound(new ResourceNotFoundException("Not found"), req);
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(notFound.getBody().message()).isEqualTo("Not found");

        ResponseEntity<GlobalExceptionHandler.ApiError> badRequest =
                handler.handleBadRequest(new BadRequestException("Bad input"), req);
        assertThat(badRequest.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<GlobalExceptionHandler.ApiError> conflict =
                handler.handleConflict(new ConflictException("Duplicate SKU"), req);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void handlesValidationErrors() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/categories");
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "category");
        bindingResult.addError(new FieldError("category", "name", "Category name is required"));
        Method dummyMethod = GlobalExceptionHandlerTest.class.getDeclaredMethod("handlesValidationErrors");
        org.springframework.core.MethodParameter param = new org.springframework.core.MethodParameter(dummyMethod, -1);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(param, bindingResult);

        ResponseEntity<GlobalExceptionHandler.ApiError> res = handler.handleValidation(ex, req);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody().validationErrors()).containsEntry("name", "Category name is required");
    }
}
