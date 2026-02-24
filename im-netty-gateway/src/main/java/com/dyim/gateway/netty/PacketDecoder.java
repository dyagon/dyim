package com.dyim.gateway.netty;

import com.dyim.shared.PacketCodec;
import com.dyim.shared.protocol.PacketProto.Packet;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;

import java.util.List;

/**
 * 将单帧 payload（LengthFieldBasedFrameDecoder 已剥掉 4 字节长度）解码为 Packet。
 */
public class PacketDecoder extends ByteToMessageDecoder {

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
        if (!in.isReadable()) {
            return;
        }
        byte[] payload = new byte[in.readableBytes()];
        in.readBytes(payload);
        Packet packet = PacketCodec.fromBytes(payload);
        out.add(packet);
    }
}
