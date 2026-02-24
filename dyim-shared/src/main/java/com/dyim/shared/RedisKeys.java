package com.dyim.shared;

/**
 * Redis 键前缀，供 Auth、Gateway、Dispatcher 等统一使用。
 */
public final class RedisKeys {

    private RedisKeys() {}

    /** Token -> UID，Auth 写入，Gateway 校验 */
    public static final String TOKEN_PREFIX = "dyim:token:";

    /** 可用 Gateway 列表（Set），Gateway 注册，Dispatcher 查询 */
    public static final String GATEWAY_SET = "dyim:gateways";

    public static String tokenKey(String token) {
        return TOKEN_PREFIX + token;
    }
}
