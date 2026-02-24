package com.dyim.shared;

/**
 * TCP 帧协议常量：LengthFieldBasedFrameDecoder 使用。
 * 帧格式: [4 字节 length (大端)] + [payload]
 */
public final class FrameConst {

    private FrameConst() {}

    /** 长度字段占用字节数 */
    public static final int LENGTH_FIELD_LENGTH = 4;

    /** 单帧最大长度（1MB） */
    public static final int MAX_FRAME_LENGTH = 1024 * 1024;
}
