package com.dyim.auth;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.dyim.shared.RedisKeys;

import java.util.UUID;

/**
 * POST /login -> { token, uid }.
 * Token 会写入 Redis 供 Gateway 鉴权。
 */
@RestController
public class LoginController {

    private static final long TOKEN_TTL_SECONDS = 24 * 3600;

    private final TokenStore tokenStore;

    public LoginController(TokenStore tokenStore) {
        this.tokenStore = tokenStore;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest request) {
        String username = request.username();
        if (username == null || username.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        long uid = Math.abs(username.hashCode()); // 简单生成 uid，生产可查 DB
        if (uid == 0) uid = 1;
        String token = UUID.randomUUID().toString();
        tokenStore.saveToken(token, uid, TOKEN_TTL_SECONDS);
        return ResponseEntity.ok(new LoginResponse(token, uid));
    }

    public static String redisKey(String token) {
        return RedisKeys.tokenKey(token);
    }

    public record LoginRequest(String username) {}
    public record LoginResponse(String token, long uid) {}
}
