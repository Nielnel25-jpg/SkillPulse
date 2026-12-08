package com.csit321g4.miljuanat.skillpulse.service;

import static org.junit.jupiter.api.Assertions.*;

import com.csit321g4.miljuanat.skillpulse.entity.Student;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

class TokenServiceTest {

    private static final String SECRET = "test-secret-key-with-plenty-of-length-12345";

    @Test
    void issueAndVerifyValidToken() {
        TokenService service = new TokenService(SECRET, 3600);
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 42L);

        String token = service.issue(student);
        assertEquals(42L, service.verifyAndExtractUserId(token));
    }

    @Test
    void rejectsTamperedSignature() {
        TokenService service = new TokenService(SECRET, 3600);
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 42L);

        String token = service.issue(student);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        ApiException ex = assertThrows(ApiException.class, () -> service.verifyAndExtractUserId(tampered));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }

    @Test
    void rejectsForgedLegacyBase64Token() {
        TokenService service = new TokenService(SECRET, 3600);
        String legacy = Base64.getEncoder().encodeToString("1:admin@skillpulse.edu:ADMIN".getBytes(StandardCharsets.UTF_8));

        ApiException ex = assertThrows(ApiException.class, () -> service.verifyAndExtractUserId(legacy));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }

    @Test
    void rejectsExpiredToken() {
        TokenService service = new TokenService(SECRET, -10);
        Student student = new Student();
        ReflectionTestUtils.setField(student, "id", 7L);

        String expired = service.issue(student);
        ApiException ex = assertThrows(ApiException.class, () -> service.verifyAndExtractUserId(expired));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }
}
