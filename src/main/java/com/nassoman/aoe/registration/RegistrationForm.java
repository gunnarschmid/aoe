package com.nassoman.aoe.registration;

/**
 * The values a visitor enters on the sign-up form (UC-028 Main Flow step 3).
 */
public record RegistrationForm(String username, String email, String password, String repeatedPassword) {
}
