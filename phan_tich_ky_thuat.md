# Bài phân tích kỹ thuật: Subprocess Management (What-if & Orphaned Node)

Việc duy trì một cấu trúc Multi-Process qua Stdio nảy sinh nhiều rủi ro vận hành. Dưới đây là phân tích và chiến lược ứng phó:

## 1. Điều gì xảy ra nếu MCP Server Crash?
* **Phân tích:** Luồng kết nối `stdin/stdout` sẽ nhận được cờ `EOF (End Of File)`. Mọi Client Request gửi đi lúc này sẽ ngay lập tức ném ra ngoại lệ `McpTransportException`. 
* **Giải pháp:** Cần cấu hình mẫu thiết kế Circuit Breaker (như Resilience4j) hoặc cơ chế Auto-Reconnect bọc lấy các hàm gọi công cụ của `postgresClient` để tránh làm chết dây chuyền (Cascading Failure) toàn bộ nghiệp vụ logistics.

## 2. Điều gì xảy ra nếu tiến trình Server bị treo (Timeout)?
* **Phân tích:** Node.js server có thể bị nghẽn Event Loop. Do `McpSyncClient` hoạt động đồng bộ (blocking io), nếu không có giới hạn, luồng (Thread) gọi đến MCP của Spring Boot sẽ bị giam giữ vĩnh বৃহত্তর (Thread Starvation).
* **Giải pháp:** Sử dụng hàm `.requestTimeout(Duration.ofSeconds(10))` khi khởi tạo `McpClient`. Nếu quá thời gian handshake hoặc thực thi tool, ngoại lệ `TimeoutException` sẽ bắn ra, giúp giải phóng Thread.

## 3. Tiến trình mồ côi (Orphaned Processes) khi Spring Boot Shutdown trên Windows:
* **Vấn đề cốt lõi:** Khi gọi `client.close()` hoặc sử dụng `.destroy()` của Java Process trên Windows, nó **chỉ tiêu diệt được tiến trình khởi tạo trực tiếp** (ở đây là `cmd.exe` hoặc `npx.cmd`). Tiến trình cha bị giết nhưng nó không giết những tiến trình con do nó tự spawn ra (ví dụ: `node.exe`). Hàng loạt file log `node.exe` sẽ tiếp tục chạy ngầm, lock database hoặc file hệ thống.
* **Giải pháp nâng cao:** Dù Spring AI / MCP SDK có cố gắng cleanup, nhưng trên môi trường Windows an toàn nhất là kết hợp một hook bắt PID và gọi lệnh Windows `taskkill /F /T /PID <PID>`:
    * Cờ `/F`: Ép buộc (Force)
    * Cờ `/T`: Giết cả cây tiến trình (Kill Tree) - Điều kiện sống còn để tiêu diệt tận gốc tiến trình mồ côi `node.exe` sinh ra từ `cmd.exe`.
