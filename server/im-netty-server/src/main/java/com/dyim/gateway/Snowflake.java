package com.dyim.gateway;

import org.springframework.stereotype.Component;

/**
 * 简单 Snowflake 风格 ID 生成器（workerId 可配置，避免多实例冲突）。
 */
@Component
public class Snowflake {

    private static final long EPOCH = 1700000000000L; // 自定义起始时间
    private static final int WORKER_BITS = 10;
    private static final int SEQUENCE_BITS = 12;
    private static final long MAX_SEQUENCE = (1L << SEQUENCE_BITS) - 1;

    private final long workerId;
    private long sequence = 0;
    private long lastTimestamp = -1;

    public Snowflake() {
        this(0);
    }

    public Snowflake(long workerId) {
        this.workerId = workerId & ((1 << WORKER_BITS) - 1);
    }

    public synchronized long nextId() {
        long now = System.currentTimeMillis();
        if (now < lastTimestamp) {
            now = lastTimestamp;
        }
        if (now == lastTimestamp) {
            sequence = (sequence + 1) & MAX_SEQUENCE;
            if (sequence == 0) {
                now++;
            }
        } else {
            sequence = 0;
        }
        lastTimestamp = now;
        return ((now - EPOCH) << (WORKER_BITS + SEQUENCE_BITS))
                | (workerId << SEQUENCE_BITS)
                | sequence;
    }
}
