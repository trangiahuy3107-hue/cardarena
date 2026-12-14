# Card Arena — bản hợp nhất

Dự án gom backend Java/Spring Boot có luật UNO và WebSocket với giao diện React/Vite vào cùng một ứng dụng. Giao diện tạo/tham gia phòng qua REST và đồng bộ trạng thái phòng, lượt chơi, bài rút/đánh, UNO và chọn màu qua WebSocket. Các thư mục dự án gốc vẫn được giữ nguyên.

## Yêu cầu

- Java 17 trở lên
- Node.js và npm

Nếu máy có nhiều bản Java, đặt `JAVA_HOME` trỏ tới JDK đầy đủ (có `bin\javac.exe`).

## Chạy toàn bộ chương trình

Mở PowerShell tại thư mục này và chạy:

```powershell
.\Run-CardArena.ps1
```

Lệnh này cài thư viện frontend nếu cần, build giao diện vào tài nguyên tĩnh của Spring Boot, sau đó khởi động server. Mở <http://localhost:8080> để tạo phòng hoặc nhập mã phòng; endpoint kiểm tra server là <http://localhost:8080/api/health>.

Để chạy frontend ở chế độ phát triển, mở hai PowerShell tại thư mục dự án:

```powershell
.\mvnw.cmd spring-boot:run
```

```powershell
cd frontend
npm ci
npm run dev
```

Vite chuyển tiếp `/api` và `/ws` sang backend ở cổng 8080. Người chơi khác có thể mở cùng địa chỉ server trên mạng nội bộ và nhập mã phòng.
Nếu lệnh Maven báo không biên dịch được Java 17, đặt `JAVA_HOME` trong cửa sổ đó tới thư mục JDK đầy đủ trước khi chạy lệnh Maven.

## Cấu trúc

- `src/main/java`: backend, quản lý phòng, luật UNO và WebSocket `/ws/game`.
- `src/main/resources`: cấu hình Spring Boot và nơi nhận giao diện đã build.
- `frontend`: giao diện React/Vite.

