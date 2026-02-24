package com.dyim.gateway.netty;

import com.dyim.shared.protocol.PacketProto;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;

/**
 * 回复 HEARTBEAT_ACK，不向后传递。
 */
public class HeartbeatHandler extends SimpleChannelInboundHandler<PacketProto.Packet> {

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, PacketProto.Packet msg) throws Exception {
        if (msg.getType() == PacketProto.PacketType.HEARTBEAT) {
            PacketProto.HeartbeatAckPacket ack = PacketProto.HeartbeatAckPacket.newBuilder()
                    .setServerTime(System.currentTimeMillis())
                    .build();
            PacketProto.Packet packet = PacketProto.Packet.newBuilder()
                    .setType(PacketProto.PacketType.HEARTBEAT_ACK)
                    .setHeartbeatAck(ack)
                    .build();
            ctx.writeAndFlush(packet);
            return;
        }
        ctx.fireChannelRead(msg);
    }
}
