package com.dyim.gateway;

import com.dyim.shared.RedisKeys;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.TimeUnit;

/**
 * 启动时把本机 Gateway 地址注册到 Redis Set，下线时移除。
 */
@Component
public class RedisGatewayRegister {

    private final StringRedisTemplate redis;
    private final GatewayConfig config;
    private volatile String registeredAddress;
    private volatile boolean running;
    private Thread heartbeat;

    public RedisGatewayRegister(StringRedisTemplate redis, GatewayConfig config) {
        this.redis = redis;
        this.config = config;
    }

    public void register() {
        String addr = config.getRegisterHost() + ":" + config.getTcpPort();
        redis.opsForSet().add(RedisKeys.GATEWAY_SET, addr);
        this.registeredAddress = addr;
        this.running = true;
        // 定时刷新存在感（可选：Redis 侧可设 key TTL，这里用定时 re-add）
        heartbeat = new Thread(() -> {
            while (running) {
                try {
                    TimeUnit.SECONDS.sleep(30);
                    if (registeredAddress != null) {
                        redis.opsForSet().add(RedisKeys.GATEWAY_SET, registeredAddress);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "gateway-register-heartbeat");
        heartbeat.setDaemon(true);
        heartbeat.start();
    }

    @PreDestroy
    public void unregister() {
        running = false;
        if (heartbeat != null) {
            heartbeat.interrupt();
        }
        if (registeredAddress != null) {
            redis.opsForSet().remove(RedisKeys.GATEWAY_SET, registeredAddress);
            registeredAddress = null;
        }
    }
}
