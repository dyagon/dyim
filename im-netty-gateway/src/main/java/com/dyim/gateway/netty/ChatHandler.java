package com.dyim.gateway.netty;

import com.dyim.shared.ErrorCode;
import com.dyim.shared.protocol.PacketProto;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import com.dyim.gateway.Snowflake;
import org.apache.rocketmq.client.apis.ClientServiceProvider;
import org.apache.rocketmq.client.apis.message.Message;
import org.apache.rocketmq.client.apis.producer.Producer;
import org.apache.rocketmq.client.apis.producer.SendReceipt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;

/**
 * 处理 CHAT 包：生成 Snowflake msgId，投递到 RocketMQ。
 */
public class ChatHandler extends SimpleChannelInboundHandler<PacketProto.Packet> {

    private static final Logger log = LoggerFactory.getLogger(ChatHandler.class);
    private static final String CHAT_TOPIC = "dyim_chat";

    private final Producer producer;
    private final ClientServiceProvider mqProvider;
    private final Snowflake snowflake;

    public ChatHandler(Producer producer, ClientServiceProvider mqProvider, Snowflake snowflake) {
        this.producer = producer;
        this.mqProvider = mqProvider;
        this.snowflake = snowflake;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, PacketProto.Packet msg) throws Exception {
        if (msg.getType() != PacketProto.PacketType.CHAT) {
            ctx.fireChannelRead(msg);
            return;
        }
        Long uid = ctx.channel().attr(ChannelAttrs.USER_ID).get();
        if (uid == null) {
            ctx.close();
            return;
        }
        if (!msg.hasChat()) {
            replyChatAck(ctx, 0, ErrorCode.BAD_REQUEST);
            return;
        }
        String content = msg.getChat().getContent();
        long toUid = msg.getChat().getToUid();
        long msgId = snowflake.nextId();
        try {
            byte[] body = buildChatMessage(uid, toUid, msgId, content);
            Message mqMsg = mqProvider.newMessageBuilder()
                    .setTopic(CHAT_TOPIC)
                    .setBody(body)
                    .setKeys(String.valueOf(msgId))
                    .build();
            SendReceipt receipt = producer.send(mqMsg);
            replyChatAck(ctx, msgId, ErrorCode.OK);
            log.debug("chat sent msgId={} from={} to={} content={}", msgId, uid, toUid, content);
        } catch (Throwable e) {
            log.warn("chat send failed", e);
            replyChatAck(ctx, 0, ErrorCode.INTERNAL_ERROR);
        }
    }

    private static byte[] buildChatMessage(long fromUid, long toUid, long msgId, String content) {
        return String.format("%d,%d,%d,%s", fromUid, toUid, msgId, content).getBytes(StandardCharsets.UTF_8);
    }

    private void replyChatAck(ChannelHandlerContext ctx, long msgId, int code) {
        PacketProto.ChatAckPacket ack = PacketProto.ChatAckPacket.newBuilder()
                .setMsgId(msgId)
                .setCode(code)
                .build();
        PacketProto.Packet packet = PacketProto.Packet.newBuilder()
                .setType(PacketProto.PacketType.CHAT_ACK)
                .setChatAck(ack)
                .build();
        ctx.writeAndFlush(packet);
    }
}
