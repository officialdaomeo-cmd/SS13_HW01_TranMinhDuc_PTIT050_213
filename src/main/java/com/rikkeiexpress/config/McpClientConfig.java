package com.rikkeiexpress.config;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import jakarta.annotation.PreDestroy;

import java.nio.file.Paths;
import java.time.Duration;

@Configuration
public class McpClientConfig {

    private McpSyncClient postgresClient;
    private McpSyncClient filesystemClient;

    @Bean
    public McpSyncClient postgresMcpClient() {
        // Cấu hình tham số cho Postgres MCP Server.
        // Bắt buộc dùng npx.cmd thay vì npx trên Windows để ProcessBuilder nhận diện được file thực thi.
        ServerParameters params = ServerParameters.builder("npx.cmd")
                .args("-y", "@modelcontextprotocol/server-postgres", 
                      "postgresql://user:password@localhost:5432/rikkei_logistics_db")
                .build();

        StdioClientTransport transport = new StdioClientTransport(params);
        
        // Khởi tạo Sync Client với Timeout chống block luồng
        this.postgresClient = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(10)) 
                .build();
        
        this.postgresClient.initialize();
        return this.postgresClient;
    }

    @Bean
    public McpSyncClient filesystemMcpClient() {
        // Chuẩn hóa Windows Path: Dùng Paths.get() để Java tự động gán dấu phân cách (separator).
        // Cách này loại bỏ hoàn toàn rủi ro lỗi escape sequence khi gõ chuỗi "C:\\data\\logistics".
        String logisticsPath = Paths.get("C:", "data", "logistics").toAbsolutePath().toString();
        
        // Ví dụ thứ 2: Sử dụng cmd.exe /c để kích hoạt npx
        ServerParameters params = ServerParameters.builder("cmd.exe")
                .args("/c", "npx", "-y", "@modelcontextprotocol/server-filesystem", logisticsPath)
                .build();

        StdioClientTransport transport = new StdioClientTransport(params);
        
        this.filesystemClient = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(10))
                .build();
                
        this.filesystemClient.initialize();
        return this.filesystemClient;
    }

    @PreDestroy
    public void onShutdown() {
        // Hook tắt an toàn (Graceful Shutdown)
        if (this.postgresClient != null) {
            this.postgresClient.close(); // Gửi tín hiệu ngắt kết nối JSON-RPC tới server
        }
        if (this.filesystemClient != null) {
            this.filesystemClient.close();
        }
    }
}
