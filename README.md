# So sánh hiệu năng gRPC (Unary / Server Streaming) và REST API trên Android

Dự án thực nghiệm đo lường và so sánh hiệu năng giao tiếp mạng (kích thước payload, thời gian phản hồi, TTFI) giữa **REST/JSON (HTTP/1.1)** và **gRPC/Protobuf (HTTP/2)** trên nền tảng Android (Kotlin) và Backend Node.js.

## Cấu trúc dự án

```text
grpc-vs-rest-android/
├── GrpcDemo/            # Ứng dụng Android (Kotlin, Jetpack Compose, Retrofit, gRPC-Kotlin)
└── grpc-demo-backend/   # Server Node.js (Express cho REST API + @grpc/grpc-js cho gRPC)
```

## Yêu cầu môi trường
Node.js (khuyến nghị bản LTS v18 trở lên)

Android Studio (bản mới hỗ trợ Kotlin 2.0 và Jetpack Compose)

Android Emulator (đã tạo sẵn ít nhất 1 máy ảo, ví dụ Pixel 7)

## Hướng dẫn cài đặt và chạy dự án
### Bước 1: Tải mã nguồn về máy

git clone [https://github.com/Hale1805/grpc-vs-rest-android.git](https://github.com/Hale1805/grpc-vs-rest-android.git)

cd grpc-vs-rest-android

### Bước 2: Khởi chạy Backend (Node.js)

Mở Terminal tại thư mục gốc của dự án và chạy:

```text
cd grpc-demo-backend

npm install

npm run dev
```

Khi khởi chạy thành công, server sẽ lắng nghe đồng thời ở 2 cổng:
```text
REST API: cổng 3000
gRPC Server: cổng 50051
```
(Giữ nguyên cửa sổ terminal này chạy ngầm trong suốt quá trình test trên Android).

### Bước 3: Khởi chạy ứng dụng Android
1. Mở Android Studio -> chọn Open.
2. Lưu ý: Chọn đúng thư mục GrpcDemo bên trong thư mục vừa clone (không mở thư mục cha chứa cả backend).
3. Chờ Android Studio chạy xong Gradle Sync để tải toàn bộ thư viện.
4. Chọn Build -> Make Project (biểu tượng cây búa) để công cụ protoc tự động biên dịch file inventory.proto và sinh ra các class dữ liệu Kotlin/Java.
5. Bật máy ảo Android (Emulator) và bấm Run (Shift + F10) để chạy ứng dụng.

## Lưu ý khi kiểm thử
- Kết nối Localhost trên máy ảo: Ứng dụng Android đang gọi tới địa chỉ 10.0.2.2 (địa chỉ mặc định để máy ảo Android trỏ ra localhost của máy tính). Nếu chạy trên điện thoại thật, cần kết nối chung Wi-Fi với máy tính, lấy IPv4 của máy tính (ipconfig) và sửa lại địa chỉ host trong code Android.
- Báo đỏ ở các class Protobuf/gRPC: Chọn Build -> Rebuild Project để ép Gradle chạy lại protoc sinh mã nguồn từ file .proto.

## Các file chính cần lưu ý khi đọc code

### 1. Phía Server Node.js (`grpc-demo-backend/`)

* `protos/inventory.proto`: File hợp đồng dữ liệu (Protobuf Schema) dùng chung giữa Server và Android. Định nghĩa cấu trúc đối tượng `Product`, các message request/response và các hàm RPC (Unary và Server Streaming) trong `InventoryService`.
* `server.js`: File thực thi chính của backend. Đảm nhiệm việc tải động file `.proto` lên RAM (qua `@grpc/proto-loader`), sinh dữ liệu sản phẩm giả bằng `@faker-js/faker`, và khởi chạy song song hai máy chủ: Express (REST API cổng `3000`) và gRPC Server (cổng `50051`) cho cả chế độ Unary lẫn Server Streaming.
* `package.json`: Quản lý danh sách thư viện cần thiết (`express`, `@grpc/grpc-js`, `@grpc/proto-loader`, `@faker-js/faker`, `nodemon`) và cấu hình lệnh chạy `npm run dev`.

### 2. Phía Android (`GrpcDemo/`)

* `app/src/main/proto/inventory.proto`: Bản sao giống hệt file `.proto` bên backend, làm đầu vào cho trình biên dịch sinh mã nguồn Kotlin/Java phía client.
* `app/build.gradle.kts`: File cấu hình thư viện và quá trình build của ứng dụng. Khai báo các dependency chính (gRPC, OkHttp, Retrofit, Gson, Coroutines, Jetpack Compose) và khối `protobuf { ... }` để công cụ `protoc` tự động sinh code khi Build Project.
* `app/src/main/AndroidManifest.xml`: Khai báo quyền truy cập Internet và bật cờ `usesCleartextTraffic` để ứng dụng Android được phép gọi API không mã hóa (`http://10.0.2.2:3000`) trên môi trường máy ảo local.
* `app/src/main/java/.../MainActivity.kt`: File giao diện (Jetpack Compose) và luồng xử lý chính của ứng dụng. Chứa cấu hình kết nối Retrofit/gRPC, xử lý gọi mạng bất đồng bộ (Coroutines & Flow), nhận dữ liệu từ 3 nút test (REST, gRPC Unary, gRPC Streaming) và tính toán các chỉ số đo lường (thời gian phản hồi, TTFI, kích thước payload).

> **Lưu ý:** Các class dữ liệu và stub của gRPC (như `Product`, `ProductList`, `InventoryServiceGrpcKt`) không được viết tay trong thư mục `src/` mà sẽ được `protoc` tự động sinh ra trong `app/build/generated/` sau khi chạy **Build Project**.

## NHƯNG TÓM LẠI CHỈ CẦN BIẾT ĐẾN: inventory.proto, server.js và MainActivity.kt LÀ ĐƯỢC RỒI, MẤY CÁI KHÁC KHÔNG QUAN TRỌNG
