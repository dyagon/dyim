package com.dyim.gateway;

import com.dyim.shared.FrameConst;
import com.dyim.gateway.netty.*;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import org.apache.rocketmq.client.apis.ClientConfiguration;
import org.apache.rocketmq.client.apis.ClientServiceProvider;
import org.apache.rocketmq.client.apis.message.Message;
import org.apache.rocketmq.client.apis.producer.Producer;
import org.apache.rocketmq.client.apis.producer.ProducerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class NettyTcpServer implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(NettyTcpServer.class);

    private final GatewayConfig config;
    private final RedisGatewayRegister gatewayRegister;
    private final StringRedisTemplate redis;
    private final Snowflake snowflake;
    private final String rocketmqEndpoints;

    private volatile boolean running;
    private NioEventLoopGroup bossGroup;
    private NioEventLoopGroup workerGroup;
    private Producer producer;
    private ClientServiceProvider mqProvider;

    public NettyTcpServer(
            GatewayConfig config,
            RedisGatewayRegister gatewayRegister,
            StringRedisTemplate redis,
            Snowflake snowflake,
            @Value("${rocketmq.endpoints:localhost:8081}") String rocketmqEndpoints) {
        this.config = config;
        this.gatewayRegister = gatewayRegister;
        this.redis = redis;
        this.snowflake = snowflake;
        this.rocketmqEndpoints = rocketmqEndpoints;
    }

    @Override
    public void start() {
        try {
            ClientConfiguration clientConfig = ClientConfiguration.newBuilder()
                    .setEndpoints(rocketmqEndpoints)
                    .build();
            mqProvider = ClientServiceProvider.loadService();
            producer = mqProvider.newProducerBuilder()
                    .setTopics("dyim_chat")
                    .setClientConfiguration(clientConfig)
                    .build();
        } catch (Throwable e) {
            throw new RuntimeException("RocketMQ producer init failed", e);
        }

        bossGroup = new NioEventLoopGroup(1);
        workerGroup = new NioEventLoopGroup();
        ServerBootstrap b = new ServerBootstrap();
        b.group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .option(ChannelOption.SO_BACKLOG, 128)
                .childOption(ChannelOption.SO_KEEPALIVE, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline()
                                .addLast(new LengthFieldBasedFrameDecoder(
                                        FrameConst.MAX_FRAME_LENGTH,
                                        0,
                                        FrameConst.LENGTH_FIELD_LENGTH,
                                        0,
                                        FrameConst.LENGTH_FIELD_LENGTH))
                                .addLast(new PacketDecoder())
                                .addLast(new PacketEncoder())
                                .addLast(new LoginHandler(redis))
                                .addLast(new ChatHandler(producer, mqProvider, snowflake))
                                .addLast(new HeartbeatHandler());
                    }
                });
        try {
            b.bind(config.getTcpPort()).sync();
            log.info("Netty TCP server started on port {}", config.getTcpPort());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
        gatewayRegister.register();
        running = true;
    }

    @Override
    public void stop() {
        running = false;
        if (bossGroup != null) bossGroup.shutdownGracefully();
        if (workerGroup != null) workerGroup.shutdownGracefully();
        if (producer != null) {
            try {
                producer.close();
            } catch (Throwable ignored) {}
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
