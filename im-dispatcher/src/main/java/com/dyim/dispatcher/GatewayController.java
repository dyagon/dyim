package com.dyim.dispatcher;

import com.dyim.shared.RedisKeys;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * GET /gateways -> 从 Redis 返回可用 Gateway 地址列表（host:port）。
 */
@RestController
public class GatewayController {

    private final StringRedisTemplate redis;

    public GatewayController(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @GetMapping("/gateways")
    public ResponseEntity<GatewaysResponse> gateways() {
        SetOperations<String, String> set = redis.opsForSet();
        Set<String> members = set.members(RedisKeys.GATEWAY_SET);
        List<String> list = members == null ? List.of() : members.stream().sorted().toList();
        return ResponseEntity.ok(new GatewaysResponse(list));
    }

    public record GatewaysResponse(List<String> gateways) {}
}
