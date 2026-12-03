package com.ginotoro.backend.dto;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

class RegisterUserDtoTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void rejectsMissingAndMalformedSignupFields() {
        RegisterUserDto dto = new RegisterUserDto();
        dto.setEmail("not-an-email");
        dto.setPassword("short");
        dto.setDisplayname(" ");

        Set<String> invalidFields = validator.validate(dto).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());

        assertTrue(invalidFields.containsAll(Set.of("email", "password", "displayname")));
    }
}
