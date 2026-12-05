package com.example.inventory_service.common;

public enum ReservationStatus {
    RESERVED,   // đang giữ, chờ seller xác nhận
    COMMITTED,  // seller đã xác nhận, hàng đã bị trừ khỏi kho
    RELEASED    // đơn bị hủy hoặc từ chối, hàng đã được trả lại
}
