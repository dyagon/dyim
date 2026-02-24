package com.dyim.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "gateway")
public class GatewayConfig {

    /** TCP 监听端口 */
    private int tcpPort = 9090;

    /** 对外注册的 host（如 host.docker.internal 或本机 IP） */
    private String registerHost = "localhost";

    /** Redis Gateway Set key 已由 RedisKeys.GATEWAY_SET 定义 */
    public int getTcpPort() {
        return tcpPort;
    }

    public void setTcpPort(int tcpPort) {
        this.tcpPort = tcpPort;
    }

    public String getRegisterHost() {
        return registerHost;
    }

    public void setRegisterHost(String registerHost) {
        this.registerHost = registerHost;
    }
}
