package com.taskflow.user;

/**
 * Application roles. Spring Security expects the {@code ROLE_} prefix,
 * which is added in {@link User#getAuthorities()}.
 */
public enum Role {
    USER,
    ADMIN
}
