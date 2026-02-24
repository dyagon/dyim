package com.dyim.gateway.netty;

import io.netty.util.AttributeKey;

public final class ChannelAttrs {

    private ChannelAttrs() {}

    public static final AttributeKey<Long> USER_ID = AttributeKey.newInstance("userId");
}
