package com.dyim.shared;

import com.dyim.shared.protocol.PacketProto.Packet;

import java.io.IOException;

/**
 * Packet 与带长度前缀的字节流互转，与 {@link FrameConst} 配合。
 */
public final class PacketCodec {

    private PacketCodec() {}

    /**
     * 将 Packet 序列化并写入 buffer（不写长度前缀，由调用方或 LengthFieldPrepender 处理）。
     * 若需「长度+body」可直接：先 writeInt(body.length)，再 writeBytes(body)。
     */
    public static byte[] toBytes(Packet packet) {
        return packet.toByteArray();
    }

    /**
     * 从字节数组反序列化 Packet（帧已去掉长度前缀后的 payload）。
     */
    public static Packet fromBytes(byte[] payload) throws IOException {
        return Packet.parseFrom(payload);
    }
}
