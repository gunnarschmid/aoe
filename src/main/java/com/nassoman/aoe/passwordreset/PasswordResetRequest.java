package com.nassoman.aoe.passwordreset;

import java.io.Serializable;

/**
 * What the visitor entered on the request form, kept in the session for "Send again"
 * (UC-030 AF-5). Never shown on a page (BR-09).
 */
public record PasswordResetRequest(String usernameOrEmail) implements Serializable {
}
