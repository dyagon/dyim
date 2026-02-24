package com.dyim.client;

import com.dyim.shared.FrameConst;
import com.dyim.shared.PacketCodec;
import com.dyim.shared.protocol.PacketProto;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 测试客户端：调用 Auth 登录 → Dispatch 获取 Gateway → TCP 连接 → 发 Login → 发 Chat → 定时 Heartbeat。
 */
public class TestClient {

    private static final String AUTH_BASE = System.getProperty("auth.base", "http://localhost:8082");
    private static final String DISPATCH_BASE = System.getProperty("dispatch.base", "http://localhost:8083");
    private static final int HEARTBEAT_INTERVAL_SEC = 30;

    public static void main(String[] args) throws Exception {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

        // 1. POST /login
        String loginBody = "{\"username\":\"testuser\"}";
        HttpRequest loginReq = HttpRequest.newBuilder()
                .uri(URI.create(AUTH_BASE + "/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(loginBody))
                .build();
        HttpResponse<String> loginRes = http.send(loginReq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (loginRes.statusCode() != 200) {
            System.err.println("Login failed: " + loginRes.statusCode() + " " + loginRes.body());
            return;
        }
        // 简单解析 {"token":"...","uid":123}
        String loginJson = loginRes.body();
        String token = extractJsonString(loginJson, "token");
        long uid = extractJsonLong(loginJson, "uid");
        System.out.println("Login OK: uid=" + uid + " token=" + token);

        // 2. GET /gateways
        HttpRequest gwReq = HttpRequest.newBuilder()
                .uri(URI.create(DISPATCH_BASE + "/gateways"))
                .GET()
                .build();
        HttpResponse<String> gwRes = http.send(gwReq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (gwRes.statusCode() != 200) {
            System.err.println("Gateways failed: " + gwRes.statusCode());
            return;
        }
        String gwJson = gwRes.body();
        String gateway = extractFirstGateway(gwJson);
        if (gateway == null || gateway.isEmpty()) {
            System.err.println("No gateway in response: " + gwJson);
            return;
        }
        String[] hostPort = gateway.split(":");
        String host = hostPort[0];
        int port = hostPort.length > 1 ? Integer.parseInt(hostPort[1]) : 9090;
        System.out.println("Gateway: " + host + ":" + port);

        // 3. TCP 连接并发 Login / Chat / Heartbeat
        NioEventLoopGroup group = new NioEventLoopGroup(1);
        try {
            Bootstrap b = new Bootstrap();
            b.group(group)
                    .channel(NioSocketChannel.class)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ChannelPipeline p = ch.pipeline();
                            p.addLast(new LengthFieldBasedFrameDecoder(
                                    FrameConst.MAX_FRAME_LENGTH, 0,
                                    FrameConst.LENGTH_FIELD_LENGTH, 0, FrameConst.LENGTH_FIELD_LENGTH));
                            p.addLast(new ClientPacketDecoder());
                            p.addLast(new ClientPacketEncoder());
                            p.addLast(new ClientInboundHandler());
                        }
                    });
            Channel channel = b.connect(host, port).sync().channel();
            System.out.println("TCP connected.");

            // 4. 发送 Login 包
            PacketProto.Packet loginPacket = PacketProto.Packet.newBuilder()
                    .setType(PacketProto.PacketType.LOGIN)
                    .setLogin(PacketProto.LoginPacket.newBuilder().setToken(token).build())
                    .build();
            channel.writeAndFlush(loginPacket);
            Thread.sleep(500);

            // 5. 发送 Chat 包
            PacketProto.Packet chatPacket = PacketProto.Packet.newBuilder()
                    .setType(PacketProto.PacketType.CHAT)
                    .setChat(PacketProto.ChatPacket.newBuilder()
                            .setContent("Hello from test client")
                            .setToUid(0)
                            .build())
                    .build();
            channel.writeAndFlush(chatPacket);
            System.out.println("Sent Chat.");

            // 6. 定时 Heartbeat
            ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "heartbeat");
                t.setDaemon(true);
                return t;
            });
            scheduler.scheduleAtFixedRate(() -> {
                if (channel.isActive()) {
                    PacketProto.Packet hb = PacketProto.Packet.newBuilder()
                            .setType(PacketProto.PacketType.HEARTBEAT)
                            .setHeartbeat(PacketProto.HeartbeatPacket.newBuilder().setTimestamp(System.currentTimeMillis()).build())
                            .build();
                    channel.writeAndFlush(hb);
                    System.out.println("Sent Heartbeat.");
                }
            }, HEARTBEAT_INTERVAL_SEC, HEARTBEAT_INTERVAL_SEC, TimeUnit.SECONDS);

            System.out.println("Client running. Press Enter to exit.");
            System.in.read();
            scheduler.shutdown();
        } finally {
            group.shutdownGracefully();
        }
    }

    private static String extractJsonString(String json, String key) {
        String search = "\"" + key + "\":\"";
        int i = json.indexOf(search);
        if (i < 0) return "";
        i += search.length();
        int j = json.indexOf('"', i);
        return j < 0 ? "" : json.substring(i, j);
    }

    private static long extractJsonLong(String json, String key) {
        String search = "\"" + key + "\":";
        int i = json.indexOf(search);
        if (i < 0) return 0;
        i += search.length();
        int j = i;
        while (j < json.length() && (Character.isDigit(json.charAt(j)) || json.charAt(j) == '-')) j++;
        try {
            return Long.parseLong(json.substring(i, j));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String extractFirstGateway(String json) {
        int arr = json.indexOf("\"gateways\":[");
        if (arr < 0) return null;
        int q = json.indexOf("\"", arr + 12);
        if (q < 0) return null;
        int q2 = json.indexOf("\"", q + 1);
        if (q2 <= q + 1) return null;
        return json.substring(q + 1, q2);
    }

    static class ClientPacketDecoder extends io.netty.handler.codec.ByteToMessageDecoder {
        @Override
        protected void decode(ChannelHandlerContext ctx, ByteBuf in, java.util.List<Object> out) throws Exception {
            if (!in.isReadable()) return;
            byte[] payload = new byte[in.readableBytes()];
            in.readBytes(payload);
            out.add(PacketCodec.fromBytes(payload));
        }
    }

    static class ClientPacketEncoder extends io.netty.handler.codec.MessageToByteEncoder<PacketProto.Packet> {
        @Override
        protected void encode(ChannelHandlerContext ctx, PacketProto.Packet msg, ByteBuf out) {
            byte[] body = PacketCodec.toBytes(msg);
            out.writeInt(body.length);
            out.writeBytes(body);
        }
    }

    static class ClientInboundHandler extends SimpleChannelInboundHandler<PacketProto.Packet> {
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, PacketProto.Packet msg) {
            switch (msg.getType()) {
                case LOGIN_ACK -> System.out.println("LoginAck: uid=" + msg.getLoginAck().getUid() + " code=" + msg.getLoginAck().getCode());
                case CHAT_ACK -> System.out.println("ChatAck: msgId=" + msg.getChatAck().getMsgId() + " code=" + msg.getChatAck().getCode());
                case HEARTBEAT_ACK -> System.out.println("HeartbeatAck: serverTime=" + msg.getHeartbeatAck().getServerTime());
                default -> {}
            }
        }
    }
}
