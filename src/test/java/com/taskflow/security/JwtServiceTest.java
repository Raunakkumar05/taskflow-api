package com.taskflow.security;

import com.taskflow.user.Role;
import com.taskflow.user.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "test-secret-key-for-unit-tests-only-1234567890";

    private final JwtService jwtService = new JwtService(SECRET, 60_000);

    private final User user = User.builder()
            .id(42L)
            .fullName("Ravi Kumar")
            .email("ravi@example.com")
            .role(Role.USER)
            .build();

    @Test
    void generatesAValidTokenContainingTheUserEmail() {
        String token = jwtService.generateToken(user);

        assertThat(token).isNotBlank();
        assertThat(jwtService.isValid(token)).isTrue();
        assertThat(jwtService.extractEmail(token)).isEqualTo("ravi@example.com");
    }

    @Test
    void rejectsATamperedToken() {
        String token = jwtService.generateToken(user);

        assertThat(jwtService.isValid(token + "x")).isFalse();
    }

    @Test
    void rejectsATokenSignedWithAnotherKey() {
        JwtService other = new JwtService("another-secret-key-with-enough-length-123456", 60_000);

        assertThat(jwtService.isValid(other.generateToken(user))).isFalse();
    }

    @Test
    void rejectsAnExpiredToken() throws InterruptedException {
        JwtService shortLived = new JwtService(SECRET, 1);
        String token = shortLived.generateToken(user);

        Thread.sleep(20);

        assertThat(shortLived.isValid(token)).isFalse();
    }

    @Test
    void refusesToStartWithAShortSecret() {
        assertThatThrownBy(() -> new JwtService("too-short", 60_000))
                .isInstanceOf(IllegalStateException.class);
    }
}
