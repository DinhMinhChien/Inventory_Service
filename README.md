# Inventory Service

Quản lý tồn kho theo sản phẩm và shop. Catalog gọi các API nội bộ để lấy số lượng hoặc tổng giá trị; Inventory nhận event Kafka để khởi tạo và cập nhật snapshot từ Catalog.

## Công nghệ và cổng

- Java 21, Spring Boot 3.5, Spring Data JPA, MySQL, Kafka.
- Eureka (`8761`), Kafka (`9092`).
- Cổng HTTP: `1004`; database cấu hình local: `inventory_service`.

## API nội bộ

| Method | Path | Mục đích |
|---|---|---|
| `POST` | `/v1/internal/inventory/quantities` | Tra số lượng theo danh sách product ID |
| `PUT` | `/v1/internal/inventory/product/{productId}` | Cập nhật tồn kho |
| `GET` | `/v1/internal/inventory/shops/{shopId}/value` | Tổng giá trị tồn kho theo shop |

API tổng giá trị chỉ tính các inventory item chưa bị xóa và có `counted = true`, theo công thức `price × quantityOnHand`. Đây là API service-to-service; Gateway không expose `/v1/internal/**`.

## Event Kafka

- `product-created`: tạo inventory item với số lượng ban đầu và snapshot giá.
- `product-updated`: cập nhật snapshot giá/trạng thái sản phẩm theo version.
- Consumer retry lỗi tạm thời; event không xử lý được được chuyển vào dead-letter topic.

## Chạy local

Khởi động MySQL, Kafka và Discovery Service trước. Từ thư mục project:

```powershell
.\mvnw.cmd spring-boot:run
```

## Cấu hình

Xem `src/main/resources/application.yaml` để biết datasource, Kafka và Eureka. Cấu hình local hiện dùng MySQL tại `localhost:3306`; nếu dùng Docker Compose, đối chiếu port host `3307`. Không expose các API nội bộ ra mạng công cộng.
