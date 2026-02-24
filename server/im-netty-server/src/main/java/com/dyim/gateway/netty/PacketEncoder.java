package com.dyim.gateway.netty;

import com.dyim.shared.FrameConst;
import com.dyim.shared.PacketCodec;
import com.dyim.shared.protocol.PacketProto.Packet;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;

/**
 * 将 Packet 编码为 [4 字节长度（大端）][body]，与 LengthFieldBasedFrameDecoder 对应。
 */
public class PacketEncoder extends MessageToByteEncoder<Packet> {

    @Override
    protected void encode(ChannelHandlerContext ctx, Packet packet, ByteBuf out) {
        byte[] body = PacketCodec.toBytes(packet);
        out.writeInt(body.length);
        out.writeBytes(body);
    }
}
