package com.dyim.auth;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class TokenStore {

    private final StringRedisTemplate redis;

    public TokenStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void saveToken(String token, long uid, long ttlSeconds) {
        String key = LoginController.redisKey(token);
        redis.opsForValue().set(key, String.valueOf(uid), ttlSeconds, TimeUnit.SECONDS);
    }

    public Long getUidByToken(String token) {
        String key = LoginController.redisKey(token);
        String val = redis.opsForValue().get(key);
        return val == null ? null : Long.parseLong(val);
    }
}
