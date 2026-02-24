package com.dyim.gateway.netty;

import com.dyim.shared.ErrorCode;
import com.dyim.shared.RedisKeys;
import com.dyim.shared.protocol.PacketProto;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 鉴权：处理 LOGIN 包，校验 token 并绑定 UserID；未登录时拒绝非 LOGIN 包。
 */
public class LoginHandler extends SimpleChannelInboundHandler<PacketProto.Packet> {

    private final StringRedisTemplate redis;

    public LoginHandler(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, PacketProto.Packet msg) throws Exception {
        if (msg.getType() == PacketProto.PacketType.LOGIN) {
            handleLogin(ctx, msg);
            return;
        }
        Long uid = ctx.channel().attr(ChannelAttrs.USER_ID).get();
        if (uid == null) {
            ctx.close();
            return;
        }
        ctx.fireChannelRead(msg);
    }

    private void handleLogin(ChannelHandlerContext ctx, PacketProto.Packet msg) {
        if (!msg.hasLogin()) {
            replyLoginAck(ctx, 0, ErrorCode.BAD_REQUEST);
            return;
        }
        String token = msg.getLogin().getToken();
        String key = RedisKeys.tokenKey(token);
        String uidStr = redis.opsForValue().get(key);
        if (uidStr == null || uidStr.isEmpty()) {
            replyLoginAck(ctx, 0, ErrorCode.INVALID_TOKEN);
            return;
        }
        long uid = Long.parseLong(uidStr);
        ctx.channel().attr(ChannelAttrs.USER_ID).set(uid);
        replyLoginAck(ctx, uid, ErrorCode.OK);
    }

    private void replyLoginAck(ChannelHandlerContext ctx, long uid, int code) {
        PacketProto.LoginAckPacket ack = PacketProto.LoginAckPacket.newBuilder()
                .setUid(uid)
                .setCode(code)
                .build();
        PacketProto.Packet packet = PacketProto.Packet.newBuilder()
                .setType(PacketProto.PacketType.LOGIN_ACK)
                .setLoginAck(ack)
                .build();
        ctx.writeAndFlush(packet);
    }
}
